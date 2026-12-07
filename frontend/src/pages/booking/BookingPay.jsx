import React, { useState, useEffect, useCallback, useRef } from 'react';
import { useNavigate } from 'react-router-dom';
import Header from '../../components/Header';
import MessengerButton from '../../components/MessengerButton';
import BookingStepper from '../../components/booking/BookingStepper';
import { useBooking } from '../../contexts/BookingContext';
import { useAuth } from '../../contexts/AuthContext';
import bookingApi from '../../api/bookingApi';
import {
  ArrowLeft,
  AlertTriangle,
  Loader2,
  Landmark,
  CheckCircle2,
  Copy,
  Check,
  RefreshCw,
  AlertCircle,
  Ticket,
} from 'lucide-react';

const BookingPay = () => {
  const navigate = useNavigate();
  const { user } = useAuth();
  const canManualConfirm = user?.role === 'ADMIN' || user?.role === 'STAFF';
  const {
    currentBooking,
    setCurrentBooking,
    holdCountdown,
    setHoldExpiresAt,
    resetBooking,
  } = useBooking();

  const [paymentInfo, setPaymentInfo] = useState(null);
  const [loadingQr, setLoadingQr] = useState(false);
  const [errorMsg, setErrorMsg] = useState('');

  const [copiedSTK, setCopiedSTK] = useState(false);
  const [copiedMemo, setCopiedMemo] = useState(false);
  const [checkingStatus, setCheckingStatus] = useState(false);
  const [goingBack, setGoingBack] = useState(false);
  const [paymentSuccess, setPaymentSuccess] = useState(false);
  const redirectTimerRef = useRef(null);

  const bookingId = currentBooking?.bookingId;
  const isExpired = Boolean(bookingId) && !paymentSuccess && holdCountdown <= 0;

  // 1. Tạo thông tin chuyển khoản VietQR thật từ Backend khi vào Bước 6
  const initBankTransfer = useCallback(async () => {
    if (!bookingId) return;
    try {
      setLoadingQr(true);
      setErrorMsg('');
      const res = await bookingApi.createBankTransfer(bookingId);
      if (res.data) {
        setPaymentInfo(res.data);
        if (res.data.expiresAt) {
          setHoldExpiresAt(res.data.expiresAt);
        }
      }
    } catch (err) {
      const code = err.response?.data?.code;
      if (code === 'BOOKING_ALREADY_PAID') {
        setPaymentSuccess(true);
        return;
      }
      setErrorMsg(
        err.response?.data?.message ||
          'Không thể tạo mã QR thanh toán lúc này. Vui lòng kiểm tra cấu hình ngân hàng.'
      );
    } finally {
      setLoadingQr(false);
    }
  }, [bookingId, setHoldExpiresAt]);

  useEffect(() => {
    initBankTransfer();
  }, [initBankTransfer]);

  // 2. Kiểm tra trạng thái đơn (polling 3 giây / lần cho đến khi đơn chuyển sang PAID)
  const checkBookingStatus = useCallback(
    async (isManual = false) => {
      if (!bookingId || paymentSuccess) return;
      try {
        if (isManual) setCheckingStatus(true);
        const res = await bookingApi.getBookingById(bookingId);
        const status = res.data?.bookingStatus;
        if (res.data) {
          setCurrentBooking(res.data);
        }
        if (status === 'PAID') {
          setPaymentSuccess(true);
          if (redirectTimerRef.current) {
            clearTimeout(redirectTimerRef.current);
          }
          redirectTimerRef.current = setTimeout(() => {
            resetBooking();
            navigate('/profile?tab=TICKETS');
          }, 2500);
        } else if (status === 'EXPIRED' || status === 'CANCELLED') {
          setErrorMsg('Đơn đặt vé đã hết hạn hoặc bị hủy. Vui lòng đặt vé mới.');
        }
      } catch (err) {
        console.error('Lỗi khi kiểm tra trạng thái đơn:', err);
      } finally {
        if (isManual) setCheckingStatus(false);
      }
    },
    [bookingId, paymentSuccess, setCurrentBooking, resetBooking, navigate]
  );

  useEffect(() => {
    if (!bookingId || paymentSuccess || isExpired) return;
    const interval = setInterval(() => {
      checkBookingStatus(false);
    }, 3000);
    return () => clearInterval(interval);
  }, [bookingId, paymentSuccess, isExpired, checkBookingStatus]);

  useEffect(() => {
    return () => {
      if (redirectTimerRef.current) {
        clearTimeout(redirectTimerRef.current);
      }
    };
  }, []);

  const handleCopy = (text, type) => {
    if (!text) return;
    navigator.clipboard.writeText(text);
    if (type === 'STK') {
      setCopiedSTK(true);
      setTimeout(() => setCopiedSTK(false), 2000);
    } else {
      setCopiedMemo(true);
      setTimeout(() => setCopiedMemo(false), 2000);
    }
  };

  const handleManualConfirm = async () => {
    if (!bookingId || paymentSuccess || checkingStatus || !canManualConfirm) return;
    try {
      setCheckingStatus(true);
      setErrorMsg('');
      await bookingApi.confirmManualPayment(bookingId);
      setCurrentBooking((prev) => (prev ? { ...prev, bookingStatus: 'PAID' } : prev));
      setPaymentSuccess(true);
      if (redirectTimerRef.current) {
        clearTimeout(redirectTimerRef.current);
      }
      redirectTimerRef.current = setTimeout(() => {
        resetBooking();
        navigate('/profile?tab=TICKETS');
      }, 2500);
    } catch (err) {
      setErrorMsg(
        err.response?.data?.message || 'Không thể xác nhận thanh toán lúc này. Vui lòng thử lại.'
      );
    } finally {
      setCheckingStatus(false);
    }
  };

  const handleBackToEdit = async () => {
    if (!bookingId || paymentSuccess) {
      navigate('/booking');
      return;
    }
    if (goingBack) return;
    try {
      setGoingBack(true);
      await bookingApi.cancelBooking(bookingId, true);
    } catch (err) {
      console.error('Lỗi khi mở lại đơn để chỉnh sửa:', err);
    } finally {
      setGoingBack(false);
      setCurrentBooking(null);
      navigate('/booking/accept');
    }
  };

  const displayBookingCode = paymentInfo?.bookingCode || currentBooking?.bookingCode || '';
  const displayAmount = Number(paymentInfo?.amount ?? currentBooking?.totalPrice ?? 0);
  const transferMemo = paymentInfo?.transferContent || displayBookingCode;
  const bankAccount = paymentInfo?.accountNumber || '';
  const bankCode = paymentInfo?.bankCode || '';
  const accountHolder = paymentInfo?.accountName || 'AKASHI CINEMA';
  const vietQrUrl = paymentInfo?.qrUrl || '';

  return (
    <div className="min-h-screen bg-[#09090b] text-white flex flex-col pb-28">
      {/* 1. Header */}
      <Header />

      {/* 2. Stepper tiến trình (Bước 6 active kèm đồng hồ đếm ngược thật) */}
      <BookingStepper currentStep={6} showTimer={Boolean(bookingId) && !paymentSuccess} />

      {/* Main Container */}
      <main className="max-w-6xl mx-auto px-4 w-full flex-1">
        {/* Navigation Bar: Quay lại điều chỉnh đơn */}
        <div className="flex items-center justify-start py-4 mb-2">
          <button
            type="button"
            disabled={goingBack}
            onClick={handleBackToEdit}
            className="inline-flex items-center gap-2 bg-zinc-800/80 hover:bg-zinc-700 active:scale-95 text-zinc-200 font-medium px-5 py-2.5 rounded-xl border border-zinc-700/60 transition cursor-pointer disabled:opacity-60"
          >
            <ArrowLeft className="w-4 h-4" />
            <span>
              {goingBack
                ? 'Đang quay lại...'
                : bookingId && !paymentSuccess
                ? 'Quay lại điều chỉnh đơn'
                : 'Về trang đặt vé'}
            </span>
          </button>
        </div>

        {!bookingId ? (
          <div className="py-16 px-6 text-center bg-zinc-900/60 border border-zinc-800 rounded-3xl space-y-4">
            <AlertCircle className="w-12 h-12 text-amber-400 mx-auto" />
            <h2 className="text-lg font-bold text-white">Chưa có đơn hàng cần thanh toán</h2>
            <p className="text-sm text-zinc-400">
              Vui lòng chọn phim, suất chiếu, ghế ngồi và xác nhận đơn trước khi thanh toán.
            </p>
            <button
              type="button"
              onClick={() => navigate('/booking')}
              className="inline-flex items-center gap-2 bg-[#e50914] hover:bg-[#b80710] text-white font-bold px-6 py-2.5 rounded-full transition cursor-pointer"
            >
              <span>Đặt vé ngay</span>
            </button>
          </div>
        ) : paymentSuccess ? (
          <div className="py-16 px-6 text-center bg-emerald-950/30 border border-emerald-600/50 rounded-3xl space-y-5 max-w-2xl mx-auto">
            <CheckCircle2 className="w-16 h-16 text-emerald-400 mx-auto stroke-[2]" />
            <h2 className="text-2xl sm:text-3xl font-black text-emerald-400 uppercase tracking-wide">
              Thanh toán thành công!
            </h2>
            <p className="text-sm sm:text-base text-zinc-200 leading-relaxed">
              Đơn hàng <span className="font-black text-white">{displayBookingCode}</span> đã được xác nhận.
              Vé điện tử đã được gửi về email của bạn và lưu trong mục <strong>Vé đã đặt</strong>.
            </p>
            <button
              type="button"
              onClick={() => {
                if (redirectTimerRef.current) {
                  clearTimeout(redirectTimerRef.current);
                }
                resetBooking();
                navigate('/profile?tab=TICKETS');
              }}
              className="inline-flex items-center gap-2 bg-[#e50914] hover:bg-[#b80710] text-white font-bold px-7 py-3 rounded-full transition cursor-pointer"
            >
              <Ticket className="w-5 h-5" />
              <span>Xem vé của tôi</span>
            </button>
          </div>
        ) : (
          <>
            {/* Banner Cảnh Báo Quan Trọng */}
            <div className="relative w-full rounded-2xl border-2 border-[#e50914] bg-gradient-to-r from-[#3b080d] via-[#1a0507] to-[#3b080d] shadow-[0_0_35px_rgba(229,9,20,0.7)] p-5 sm:p-7 mb-10 overflow-hidden">
              <div className="flex items-center justify-between gap-4">
                <div className="flex-shrink-0 text-amber-400 hidden sm:block">
                  <AlertTriangle className="w-12 h-12 stroke-[2.5] drop-shadow-[0_0_10px_rgba(251,191,36,0.6)]" />
                </div>

                <div className="flex flex-col items-center text-center flex-1">
                  <h2 className="text-lg sm:text-2xl font-black text-amber-400 tracking-wider uppercase drop-shadow-[0_0_8px_rgba(251,191,36,0.5)]">
                    CẢNH BÁO QUAN TRỌNG
                  </h2>
                  <p className="text-sm sm:text-base font-bold text-white mt-1.5 leading-relaxed">
                    Vui lòng không thoát trang và chuyển khoản ĐÚNG số tiền + nội dung để hệ thống tự động xác nhận vé
                  </p>
                </div>

                <div className="flex-shrink-0 text-amber-400 hidden sm:block">
                  <AlertTriangle className="w-12 h-12 stroke-[2.5] drop-shadow-[0_0_10px_rgba(251,191,36,0.6)]" />
                </div>
              </div>
            </div>

            {isExpired && (
              <div
                role="alert"
                className="mb-8 p-5 rounded-2xl bg-red-950/50 border border-red-600/60 text-red-200 flex flex-col sm:flex-row items-center justify-between gap-4"
              >
                <span className="text-sm font-semibold">
                  Thời gian thanh toán đã hết hạn. Ghế đã được nhả — vui lòng đặt lại đơn mới.
                </span>
                <button
                  type="button"
                  onClick={() => {
                    resetBooking();
                    navigate('/booking');
                  }}
                  className="bg-[#e50914] hover:bg-[#b80710] text-white text-xs font-bold px-5 py-2.5 rounded-xl whitespace-nowrap cursor-pointer"
                >
                  Đặt vé mới
                </button>
              </div>
            )}

            {errorMsg && !isExpired && (
              <div
                role="alert"
                className="mb-8 p-5 rounded-2xl bg-red-950/40 border border-red-500/40 text-red-300 text-sm flex flex-col sm:flex-row items-center justify-between gap-4"
              >
                <span>{errorMsg}</span>
                <button
                  type="button"
                  onClick={initBankTransfer}
                  className="bg-zinc-800 hover:bg-zinc-700 text-white text-xs font-bold px-4 py-2 rounded-xl cursor-pointer whitespace-nowrap"
                >
                  Thử lại
                </button>
              </div>
            )}

            {/* Bố cục 2 Cột: Quét QR & Chi tiết đơn hàng */}
            <div className="grid grid-cols-1 lg:grid-cols-2 gap-10 items-start">
              {/* CỘT TRÁI: Quét mã QR thật từ SePay */}
              <div className="flex flex-col items-center text-center">
                <h3 className="text-base sm:text-lg font-black uppercase tracking-wider text-white">
                  QUÉT MÃ QR ĐỂ THANH TOÁN
                </h3>
                <p className="text-xs sm:text-sm text-zinc-400 mt-1 mb-6">
                  Mở ứng dụng ngân hàng bất kỳ để quét mã VietQR
                </p>

                <div className="bg-white rounded-3xl p-5 shadow-[0_15px_40px_rgba(0,0,0,0.8)] border border-zinc-200 w-full max-w-xs min-h-[280px] flex flex-col items-center justify-center">
                  {loadingQr ? (
                    <div className="flex flex-col items-center gap-3 text-zinc-600 py-12">
                      <Loader2 className="w-8 h-8 animate-spin text-[#e50914]" />
                      <span className="text-xs font-semibold">Đang tạo mã QR...</span>
                    </div>
                  ) : vietQrUrl ? (
                    <img
                      src={vietQrUrl}
                      alt={`VietQR ${bankCode}`}
                      className="w-full aspect-square object-contain rounded-xl"
                    />
                  ) : (
                    <p className="text-xs text-zinc-500 py-10 px-4">
                      Chưa tải được mã QR. Vui lòng kiểm tra cấu hình SEPAY trong file .env.
                    </p>
                  )}
                </div>

                {/* Thông tin tài khoản ngân hàng */}
                {bankAccount && (
                  <div className="mt-5 flex flex-col items-center gap-1.5 text-zinc-300">
                    <div className="flex items-center gap-2 text-sm font-semibold">
                      <Landmark className="w-4 h-4 text-red-500" />
                      <span>
                        {accountHolder} - {bankCode}
                      </span>
                    </div>
                    <div className="flex items-center gap-2 text-sm sm:text-base font-black tracking-wide text-white">
                      <span>
                        STK: {bankAccount} | {bankCode}
                      </span>
                      <button
                        type="button"
                        onClick={() => handleCopy(bankAccount, 'STK')}
                        className="p-1 rounded hover:bg-zinc-800 text-zinc-400 hover:text-white transition cursor-pointer"
                        title="Sao chép STK"
                      >
                        {copiedSTK ? (
                          <Check className="w-4 h-4 text-green-400" />
                        ) : (
                          <Copy className="w-4 h-4" />
                        )}
                      </button>
                    </div>
                  </div>
                )}
              </div>

              {/* CỘT PHẢI: Chi tiết đơn hàng & Trạng thái tự động */}
              <div className="flex flex-col gap-6 lg:pl-6">
                <h3 className="text-base sm:text-lg font-black uppercase tracking-wider text-white">
                  CHI TIẾT ĐƠN HÀNG
                </h3>

                <div className="flex flex-col gap-4 text-base">
                  <div className="flex items-center gap-2">
                    <span className="text-zinc-400 font-medium">Mã đơn hàng:</span>
                    <span className="font-extrabold text-white">{displayBookingCode}</span>
                  </div>

                  {currentBooking?.movieTitle && (
                    <div className="flex items-center gap-2">
                      <span className="text-zinc-400 font-medium">Phim:</span>
                      <span className="font-bold text-zinc-100">{currentBooking.movieTitle}</span>
                    </div>
                  )}

                  {currentBooking?.seats?.length > 0 && (
                    <div className="flex items-center gap-2">
                      <span className="text-zinc-400 font-medium">Ghế:</span>
                      <span className="font-bold text-zinc-100">
                        {currentBooking.seats.map((s) => s.label).join(', ')}
                      </span>
                    </div>
                  )}

                  <div className="flex items-baseline gap-2">
                    <span className="text-zinc-400 font-medium">Số tiền cần thanh toán:</span>
                    <span className="text-2xl sm:text-3xl font-black text-[#e50914] drop-shadow-[0_0_12px_rgba(229,9,20,0.6)]">
                      {displayAmount.toLocaleString('vi-VN')} đ
                    </span>
                  </div>

                  <div className="flex items-center gap-2">
                    <span className="text-zinc-400 font-medium">Nội dung CK:</span>
                    <span className="font-black text-amber-400 tracking-wider">
                      {transferMemo}
                    </span>
                    <button
                      type="button"
                      onClick={() => handleCopy(transferMemo, 'MEMO')}
                      className="p-1 rounded hover:bg-zinc-800 text-zinc-400 hover:text-white transition cursor-pointer"
                      title="Sao chép nội dung CK"
                    >
                      {copiedMemo ? (
                        <Check className="w-4 h-4 text-green-400" />
                      ) : (
                        <Copy className="w-4 h-4" />
                      )}
                    </button>
                  </div>
                </div>

                {/* Trạng thái chờ xác nhận tự động qua Webhook SePay */}
                <div className="mt-4 flex flex-col items-start gap-3">
                  <div className="flex items-center gap-3 py-2 text-amber-400 font-bold text-base sm:text-lg">
                    <Loader2 className="w-6 h-6 animate-spin text-cyan-400 stroke-[2.5]" />
                    <span>Đang chờ hệ thống xác nhận thanh toán...</span>
                  </div>

                  {canManualConfirm && (
                    <button
                      type="button"
                      disabled={checkingStatus || isExpired}
                      onClick={handleManualConfirm}
                      className="inline-flex items-center justify-center gap-2 w-full sm:w-auto min-w-[220px] bg-[#e50914] hover:bg-[#b80710] active:scale-95 text-white font-black text-sm sm:text-base py-3.5 px-8 rounded-2xl shadow-[0_4px_20px_rgba(229,9,20,0.5)] transition duration-200 mt-1 cursor-pointer disabled:opacity-50"
                    >
                      <RefreshCw className={`w-4 h-4 ${checkingStatus ? 'animate-spin' : ''}`} />
                      <span>{checkingStatus ? 'Đang xác nhận...' : 'Tôi đã thanh toán rồi'}</span>
                    </button>
                  )}

                  <p className="text-xs text-zinc-500 mt-2 flex items-center gap-1.5">
                    <span>⚠ Lưu ý:</span>
                    <span>Nhập ĐÚNG số tiền và nội dung chuyển khoản ({transferMemo})</span>
                  </p>
                </div>
              </div>
            </div>
          </>
        )}
      </main>

      {/* 3. Floating Messenger Button */}
      <MessengerButton />
    </div>
  );
};

export default BookingPay;
