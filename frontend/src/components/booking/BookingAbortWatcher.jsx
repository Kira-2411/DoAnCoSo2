import React, { useEffect, useRef, useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { XCircle, RotateCcw, X } from 'lucide-react';
import { useBooking } from '../../contexts/BookingContext';
import bookingApi from '../../api/bookingApi';

const ACTIVE_BOOKING_PATHS = ['/booking/food', '/booking/seat', '/booking/accept', '/booking/pay'];

const BookingAbortWatcher = () => {
  const location = useLocation();
  const navigate = useNavigate();
  const {
    selectedShowtime,
    selectedSeats,
    holderToken,
    holdCountdown,
    currentBooking,
    resetBooking,
  } = useBooking();

  const [cancelledOpen, setCancelledOpen] = useState(false);

  const prevPathRef = useRef(location.pathname);
  const paidCompletedRef = useRef(false);
  const activeSnapshotRef = useRef({
    hasActiveFlow: false,
    showId: null,
    holderToken: null,
    unpaidBookingId: null,
  });

  // Ghi nhận khi đơn đã thanh toán thành công để không báo "Đã hủy vé" lúc chuyển sang trang Vé của tôi
  useEffect(() => {
    if (currentBooking?.bookingStatus === 'PAID') {
      paidCompletedRef.current = true;
    } else if (
      ACTIVE_BOOKING_PATHS.includes(location.pathname) &&
      (selectedSeats.length > 0 || (holderToken && holdCountdown > 0))
    ) {
      paidCompletedRef.current = false;
    }
  }, [
    location.pathname,
    currentBooking?.bookingStatus,
    selectedSeats.length,
    holderToken,
    holdCountdown,
  ]);

  // Luôn giữ snapshot mới nhất của phiên chọn ghế / giữ ghế / đơn chờ thanh toán
  useEffect(() => {
    const isUnpaidBooking =
      Boolean(currentBooking?.bookingId) && currentBooking?.bookingStatus !== 'PAID';
    const isHoldingSeat = Boolean(holderToken && holdCountdown > 0);
    const hasPickedSeats = selectedSeats.length > 0;

    activeSnapshotRef.current = {
      hasActiveFlow: hasPickedSeats || isHoldingSeat || isUnpaidBooking,
      showId: selectedShowtime?.showId ?? selectedShowtime?.id ?? currentBooking?.showId ?? null,
      holderToken: holderToken || null,
      unpaidBookingId: isUnpaidBooking ? currentBooking.bookingId : null,
    };
  }, [
    selectedSeats.length,
    holderToken,
    holdCountdown,
    currentBooking,
    selectedShowtime,
  ]);

  // Phát hiện khi người dùng rời khỏi luồng chọn ghế / xác nhận / thanh toán giữa chừng
  useEffect(() => {
    const prevPath = prevPathRef.current;
    const nextPath = location.pathname;
    prevPathRef.current = nextPath;

    if (prevPath === nextPath) return;

    const wasInActiveStep = ACTIVE_BOOKING_PATHS.includes(prevPath);
    const isStillInActiveStep = ACTIVE_BOOKING_PATHS.includes(nextPath);

    if (!wasInActiveStep || isStillInActiveStep) return;

    // Ngoại lệ 1: Đã thanh toán xong
    if (paidCompletedRef.current) {
      paidCompletedRef.current = false;
      return;
    }

    // Ngoại lệ 2: Chưa đăng nhập ở bước chọn ghế và hệ thống chuyển sang trang đăng nhập
    if (nextPath === '/login' && location.state?.from === '/booking/seat') {
      return;
    }

    const snapshot = activeSnapshotRef.current;
    if (!snapshot.hasActiveFlow) return;

    // Hủy đơn PENDING (nếu đã tạo) hoặc nhả ghế đang giữ trên backend để trả ghế ngay lập tức
    if (snapshot.unpaidBookingId) {
      bookingApi.cancelBooking(snapshot.unpaidBookingId, false).catch(() => {});
    } else if (snapshot.showId && snapshot.holderToken) {
      bookingApi
        .releaseSeats({
          showId: snapshot.showId,
          holderToken: snapshot.holderToken,
        })
        .catch(() => {});
    }

    resetBooking();
    setCancelledOpen(true);
  }, [location.pathname, location.state, resetBooking]);

  // Cảnh báo mặc định của trình duyệt khi đang có đồng hồ giữ ghế mà đóng tab / tải lại trang
  useEffect(() => {
    const isTimerRunning =
      ACTIVE_BOOKING_PATHS.includes(location.pathname) &&
      !paidCompletedRef.current &&
      holdCountdown > 0 &&
      (selectedSeats.length > 0 ||
        Boolean(holderToken) ||
        (Boolean(currentBooking?.bookingId) && currentBooking?.bookingStatus !== 'PAID'));

    if (!isTimerRunning) return;

    const handleBeforeUnload = (event) => {
      event.preventDefault();
      event.returnValue = '';
    };

    window.addEventListener('beforeunload', handleBeforeUnload);
    return () => window.removeEventListener('beforeunload', handleBeforeUnload);
  }, [location.pathname, selectedSeats.length, holderToken, holdCountdown, currentBooking]);

  // Cho phép đóng modal bằng phím Escape
  useEffect(() => {
    if (!cancelledOpen) return;
    const handleKeyDown = (e) => {
      if (e.key === 'Escape') {
        setCancelledOpen(false);
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [cancelledOpen]);

  if (!cancelledOpen) return null;

  return (
    <div
      className="fixed inset-0 z-[100] flex items-center justify-center bg-black/75 backdrop-blur-sm px-4"
      role="alertdialog"
      aria-modal="true"
      aria-labelledby="booking-cancelled-title"
      aria-describedby="booking-cancelled-desc"
    >
      <div className="relative w-full max-w-md rounded-3xl border border-red-500/40 bg-zinc-950 p-6 sm:p-8 text-center shadow-[0_20px_60px_rgba(229,9,20,0.35)]">
        <button
          type="button"
          onClick={() => setCancelledOpen(false)}
          aria-label="Đóng thông báo"
          className="absolute right-4 top-4 rounded-full p-1.5 text-zinc-400 hover:bg-zinc-800 hover:text-white transition cursor-pointer"
        >
          <X className="w-5 h-5" />
        </button>

        <div className="mx-auto mb-4 flex h-16 w-16 items-center justify-center rounded-full bg-red-500/15 border border-red-500/40">
          <XCircle className="h-9 w-9 text-[#e50914] stroke-[2.2]" />
        </div>

        <h2
          id="booking-cancelled-title"
          className="text-2xl font-black uppercase tracking-wide text-red-500"
        >
          Đã hủy vé
        </h2>

        <p
          id="booking-cancelled-desc"
          className="mt-3 text-sm sm:text-base text-zinc-300 leading-relaxed"
        >
          Bạn đã thoát ra giữa chừng trong quá trình chọn ghế / thanh toán. Ghế đang chọn đã được hủy và trả lại hệ thống.
        </p>

        <div className="mt-6 flex flex-col sm:flex-row items-center justify-center gap-3">
          <button
            type="button"
            onClick={() => {
              setCancelledOpen(false);
              navigate('/booking');
            }}
            className="w-full sm:w-auto inline-flex items-center justify-center gap-2 rounded-full bg-[#e50914] hover:bg-[#b80710] px-6 py-2.5 text-sm font-bold text-white transition cursor-pointer"
          >
            <RotateCcw className="w-4 h-4" />
            <span>Đặt vé lại</span>
          </button>

          <button
            type="button"
            onClick={() => setCancelledOpen(false)}
            className="w-full sm:w-auto rounded-full border border-zinc-700 bg-zinc-900 hover:bg-zinc-800 px-6 py-2.5 text-sm font-semibold text-zinc-200 transition cursor-pointer"
          >
            Đóng
          </button>
        </div>
      </div>
    </div>
  );
};

export default BookingAbortWatcher;
