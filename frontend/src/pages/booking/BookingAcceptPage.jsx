import React, { useState, useEffect, useMemo, useCallback } from 'react';
import { useNavigate } from 'react-router-dom';
import Header from '../../components/Header';
import MessengerButton from '../../components/MessengerButton';
import BookingStepper from '../../components/booking/BookingStepper';
import { useBooking } from '../../contexts/BookingContext';
import bookingApi from '../../api/bookingApi';
import { ArrowLeft, Tag, Loader2, X, CheckCircle2, AlertCircle } from 'lucide-react';

const BookingAcceptPage = () => {
  const navigate = useNavigate();
  const {
    selectedMovie,
    selectedShowtime,
    selectedSeats,
    selectedFoods,
    foodsCatalog,
    holderToken,
    setHolderToken,
    setHoldExpiresAt,
    holdCountdown,
    setCurrentBooking,
    appliedPromoCode,
    setAppliedPromoCode,
    discountAmount,
    setDiscountAmount,
    seatTotal,
    foodTotal,
    grandTotal,
  } = useBooking();

  const [promoInput, setPromoInput] = useState(appliedPromoCode || '');
  const [promoLoading, setPromoLoading] = useState(false);
  const [promoError, setPromoError] = useState('');
  const [promoSuccess, setPromoSuccess] = useState('');

  const [previewData, setPreviewData] = useState(null);
  const [previewLoading, setPreviewLoading] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState('');

  const showtimeId = selectedShowtime?.showId ?? selectedShowtime?.id;

  const foodsPayload = useMemo(() => {
    return Object.entries(selectedFoods)
      .filter(([, qty]) => Number(qty) > 0)
      .map(([foodId, qty]) => ({
        foodId: Number(foodId),
        quantity: Number(qty),
      }));
  }, [selectedFoods]);

  // Gọi API preview từ backend để luôn hiển thị giá thật (ghế + đồ ăn + mã khuyến mãi)
  const fetchPreview = useCallback(
    async (promoCodeToUse) => {
      if (!showtimeId || !holderToken) return;
      try {
        setPreviewLoading(true);
        const res = await bookingApi.previewBooking({
          showId: showtimeId,
          holderToken,
          foods: foodsPayload,
          promoCode: promoCodeToUse || null,
        });
        if (res.data) {
          setPreviewData(res.data);
          setDiscountAmount(Number(res.data.discountAmount || 0));
          setAppliedPromoCode(res.data.promoCode || '');
          if (res.data.expiresAt) {
            setHoldExpiresAt(res.data.expiresAt);
          }
        }
      } catch (err) {
        console.error('Lỗi khi xem trước đơn đặt vé:', err);
        const msg = err.response?.data?.message || 'Phiên giữ ghế đã hết hạn hoặc không hợp lệ.';
        setSubmitError(msg);
      } finally {
        setPreviewLoading(false);
      }
    },
    [showtimeId, holderToken, foodsPayload, setDiscountAmount, setAppliedPromoCode, setHoldExpiresAt]
  );

  useEffect(() => {
    fetchPreview(appliedPromoCode || null);
  }, [showtimeId, holderToken]);

  const handleApplyPromo = async (e) => {
    e.preventDefault();
    const code = promoInput.trim().toUpperCase();
    if (!code) {
      setPromoError('Vui lòng nhập mã khuyến mãi.');
      return;
    }

    try {
      setPromoLoading(true);
      setPromoError('');
      setPromoSuccess('');
      const res = await bookingApi.previewBooking({
        showId: showtimeId,
        holderToken,
        foods: foodsPayload,
        promoCode: code,
      });

      if (res.data) {
        setPreviewData(res.data);
        setAppliedPromoCode(res.data.promoCode || code);
        setDiscountAmount(Number(res.data.discountAmount || 0));
        setPromoSuccess(
          `Đã áp dụng mã ${res.data.promoCode || code} (-${Number(res.data.discountAmount || 0).toLocaleString('vi-VN')} đ)`
        );
      }
    } catch (err) {
      const msg = err.response?.data?.message || 'Mã khuyến mãi không hợp lệ.';
      setPromoError(msg);
    } finally {
      setPromoLoading(false);
    }
  };

  const handleRemovePromo = async () => {
    setPromoInput('');
    setPromoError('');
    setPromoSuccess('');
    setAppliedPromoCode('');
    setDiscountAmount(0);
    await fetchPreview(null);
  };

  const handleBack = async () => {
    // Nhả ghế đang giữ trước khi quay lại chọn ghế khác
    if (showtimeId && holderToken) {
      try {
        await bookingApi.releaseSeats({ showId: showtimeId, holderToken });
      } catch (err) {
        console.error('Lỗi khi nhả ghế:', err);
      }
      setHolderToken(null);
      setHoldExpiresAt(null);
    }
    navigate('/booking/seat');
  };

  const handleConfirmAndPay = async () => {
    if (submitting) return;
    if (holdCountdown <= 0) {
      setSubmitError('Thời gian giữ ghế đã hết hạn. Vui lòng quay lại chọn ghế.');
      return;
    }

    try {
      setSubmitting(true);
      setSubmitError('');
      const res = await bookingApi.createBooking({
        showId: showtimeId,
        holderToken,
        foods: foodsPayload,
        promoCode: appliedPromoCode || null,
      });

      if (res.data) {
        setCurrentBooking(res.data);
        if (res.data.expiresAt) {
          setHoldExpiresAt(res.data.expiresAt);
        }
        navigate('/booking/pay');
      }
    } catch (err) {
      const msg =
        err.response?.data?.message || 'Không thể tạo đơn đặt vé lúc này. Vui lòng thử lại.';
      setSubmitError(msg);
    } finally {
      setSubmitting(false);
    }
  };

  const isMissingData = !selectedMovie || !selectedShowtime || selectedSeats.length === 0 || !holderToken;
  const isExpired = Boolean(holderToken) && holdCountdown <= 0;

  // Ưu tiên số liệu tính từ backend (previewData), fallback về context khi đang tải
  const displaySeatTotal = previewData ? Number(previewData.seatSubtotal || 0) : seatTotal;
  const displayFoodTotal = previewData ? Number(previewData.foodSubtotal || 0) : foodTotal;
  const displayDiscount = previewData ? Number(previewData.discountAmount || 0) : discountAmount;
  const displayTotalPrice = previewData ? Number(previewData.totalPrice || 0) : grandTotal;

  const seatCodesText = previewData?.seats?.length
    ? previewData.seats.map((s) => s.label).join(', ')
    : selectedSeats.map((s) => s.code).join(', ');
  const seatCount = previewData?.seats?.length || selectedSeats.length;

  const displayFoods = previewData?.foods
    ? previewData.foods
    : Object.entries(selectedFoods)
        .filter(([, qty]) => Number(qty) > 0)
        .map(([foodId, qty]) => {
          const found = foodsCatalog.find((f) => String(f.id) === String(foodId));
          if (!found) return null;
          return {
            foodId: found.foodId,
            name: found.shortName || found.name,
            quantity: qty,
            unitPrice: found.price,
            lineTotal: found.price * qty,
          };
        })
        .filter(Boolean);

  return (
    <div className="min-h-screen bg-[#09090b] text-white flex flex-col pb-28">
      {/* 1. Header */}
      <Header />

      {/* 2. Stepper tiến trình (Bước 5 active kèm bộ đếm ngược giữ ghế thật) */}
      <BookingStepper currentStep={5} showTimer={!isMissingData} />

      {/* Main Container */}
      <main className="max-w-4xl mx-auto px-4 w-full flex-1">
        {/* Navigation Bar: Quay lại */}
        <div className="flex items-center justify-start py-4 mb-3">
          <button
            type="button"
            onClick={handleBack}
            disabled={submitting}
            className="inline-flex items-center gap-2 bg-zinc-800/80 hover:bg-zinc-700 active:scale-95 text-zinc-200 font-medium px-5 py-2.5 rounded-xl border border-zinc-700/60 transition cursor-pointer disabled:opacity-50"
          >
            <ArrowLeft className="w-4 h-4" />
            <span>Quay lại chọn ghế</span>
          </button>
        </div>

        {isMissingData ? (
          <div className="py-16 px-6 text-center bg-zinc-900/60 border border-zinc-800 rounded-3xl space-y-4">
            <AlertCircle className="w-12 h-12 text-amber-400 mx-auto" />
            <h2 className="text-lg font-bold text-white">Chưa có thông tin giữ ghế</h2>
            <p className="text-sm text-zinc-400">
              Vui lòng chọn phim, suất chiếu và ghế ngồi trước khi xem lại đơn hàng.
            </p>
            <button
              type="button"
              onClick={() => navigate('/booking')}
              className="inline-flex items-center gap-2 bg-[#e50914] hover:bg-[#b80710] text-white font-bold px-6 py-2.5 rounded-full transition cursor-pointer"
            >
              <span>Bắt đầu đặt vé</span>
            </button>
          </div>
        ) : (
          <div className="bg-zinc-900/60 border border-zinc-800/90 rounded-3xl p-6 sm:p-10 shadow-2xl backdrop-blur-md">
            {/* Tiêu đề màu cam đậm */}
            <h2 className="text-xl sm:text-2xl font-black text-[#f59e0b] tracking-wider text-center uppercase mb-8 drop-shadow-[0_0_10px_rgba(245,158,11,0.3)]">
              XEM LẠI ĐƠN CỦA BẠN :
            </h2>

            {isExpired && (
              <div
                role="alert"
                className="mb-6 p-4 rounded-xl bg-red-950/50 border border-red-600/50 text-red-200 text-sm flex items-center justify-between gap-4"
              >
                <span>Thời gian giữ ghế đã hết hạn. Vui lòng quay lại để chọn ghế mới.</span>
                <button
                  type="button"
                  onClick={handleBack}
                  className="bg-[#e50914] hover:bg-[#b80710] text-white text-xs font-bold px-4 py-2 rounded-lg whitespace-nowrap cursor-pointer"
                >
                  Chọn lại ghế
                </button>
              </div>
            )}

            {submitError && !isExpired && (
              <div
                role="alert"
                className="mb-6 p-4 rounded-xl bg-red-950/40 border border-red-500/40 text-red-300 text-sm font-medium"
              >
                {submitError}
              </div>
            )}

            <div className="flex flex-col gap-6">
              {/* Hàng 1: Thông tin Phim & Suất chiếu */}
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-6 pb-6 border-b border-zinc-800/70">
                <div>
                  <span className="text-[11px] font-bold uppercase tracking-wider text-zinc-400 block mb-1">
                    PHIM
                  </span>
                  <h3 className="text-xl sm:text-2xl font-black text-white tracking-wide uppercase">
                    {selectedMovie.title}
                  </h3>
                  <span className="inline-block mt-1 text-sm font-bold text-[#e50914]">
                    {selectedMovie.format || '2D - Phụ đề'} • {selectedMovie.ageRating || 'P'}
                  </span>
                </div>

                <div>
                  <span className="text-[11px] font-bold uppercase tracking-wider text-zinc-400 block mb-1">
                    SUẤT CHIẾU
                  </span>
                  <div className="text-base sm:text-lg font-bold text-zinc-200">
                    Suất: {selectedShowtime.time || selectedShowtime.startTime} | {selectedShowtime.dateFormatted}
                  </div>
                  <div className="text-sm font-medium text-zinc-400 mt-0.5">
                    {selectedShowtime.roomName || selectedShowtime.room}
                  </div>
                </div>
              </div>

              {/* Hàng 2: Ghế ngồi */}
              <div className="pb-6 border-b border-zinc-800/70">
                <span className="text-[11px] font-bold uppercase tracking-wider text-zinc-400 block mb-2">
                  GHẾ NGỒI
                </span>
                <div className="flex items-center justify-between gap-4">
                  <span className="text-base sm:text-lg font-bold text-zinc-200">
                    {seatCount} ghế ({seatCodesText})
                  </span>
                  <span className="text-base sm:text-lg font-black text-white whitespace-nowrap">
                    {displaySeatTotal.toLocaleString('vi-VN')} đ
                  </span>
                </div>
              </div>

              {/* Hàng 3: Đồ ăn & Combo */}
              <div className="pb-6 border-b border-zinc-800/70">
                <span className="text-[11px] font-bold uppercase tracking-wider text-zinc-400 block mb-2">
                  ĐỒ ĂN
                </span>
                {displayFoods.length > 0 ? (
                  <div className="flex flex-col gap-2">
                    {displayFoods.map((food) => (
                      <div key={food.foodId} className="flex items-center justify-between gap-4">
                        <span className="text-base font-semibold text-zinc-300">
                          {food.name} {food.quantity > 1 && `(x${food.quantity})`}
                        </span>
                        <span className="text-base font-black text-white whitespace-nowrap">
                          {Number(food.lineTotal || 0).toLocaleString('vi-VN')} đ
                        </span>
                      </div>
                    ))}
                  </div>
                ) : (
                  <div className="flex items-center justify-between text-zinc-500 italic text-sm">
                    <span>Không chọn đồ ăn kèm</span>
                    <span>0 đ</span>
                  </div>
                )}
              </div>

              {/* Hàng 4: Mã khuyến mãi (Voucher) */}
              <div className="pb-6 border-b border-zinc-800/70 space-y-3">
                <span className="text-[11px] font-bold uppercase tracking-wider text-zinc-400 block">
                  MÃ KHUYẾN MÃI
                </span>

                <form onSubmit={handleApplyPromo} noValidate className="flex flex-col sm:flex-row gap-2.5">
                  <div className="relative flex-1">
                    <Tag className="w-4 h-4 text-zinc-500 absolute left-3.5 top-1/2 -translate-y-1/2" />
                    <input
                      type="text"
                      value={promoInput}
                      onChange={(e) => {
                        setPromoInput(e.target.value);
                        if (promoError) setPromoError('');
                      }}
                      placeholder="Nhập mã giảm giá (nếu có)..."
                      disabled={promoLoading || isExpired || submitting}
                      aria-invalid={Boolean(promoError)}
                      className="w-full bg-zinc-950/70 border border-zinc-700 focus:border-[#e50914] rounded-xl pl-10 pr-4 py-2.5 text-sm text-white placeholder-zinc-500 outline-none uppercase"
                    />
                  </div>

                  {appliedPromoCode ? (
                    <button
                      type="button"
                      onClick={handleRemovePromo}
                      disabled={promoLoading || submitting}
                      className="inline-flex items-center justify-center gap-1.5 px-5 py-2.5 rounded-xl bg-zinc-800 hover:bg-zinc-700 text-zinc-200 text-sm font-bold transition cursor-pointer"
                    >
                      <X className="w-4 h-4" />
                      <span>Gỡ mã</span>
                    </button>
                  ) : (
                    <button
                      type="submit"
                      disabled={promoLoading || isExpired || submitting}
                      className="inline-flex items-center justify-center gap-2 px-6 py-2.5 rounded-xl bg-zinc-800 hover:bg-zinc-700 border border-zinc-700 text-white text-sm font-bold transition cursor-pointer disabled:opacity-50"
                    >
                      {promoLoading && <Loader2 className="w-4 h-4 animate-spin" />}
                      <span>Áp dụng</span>
                    </button>
                  )}
                </form>

                {promoError && (
                  <p role="alert" className="text-xs text-red-400 font-medium">
                    {promoError}
                  </p>
                )}

                {promoSuccess && (
                  <p className="text-xs text-emerald-400 font-semibold flex items-center gap-1.5">
                    <CheckCircle2 className="w-4 h-4" />
                    <span>{promoSuccess}</span>
                  </p>
                )}

                {displayDiscount > 0 && (
                  <div className="flex items-center justify-between text-sm pt-1">
                    <span className="text-emerald-400 font-semibold">
                      Giảm giá ({appliedPromoCode})
                    </span>
                    <span className="text-emerald-400 font-black">
                      -{displayDiscount.toLocaleString('vi-VN')} đ
                    </span>
                  </div>
                )}
              </div>

              {/* Hàng 5: Tổng cộng */}
              <div className="pt-2 flex items-center justify-between">
                <div>
                  <span className="text-xl sm:text-2xl font-black text-white uppercase tracking-wider block">
                    TỔNG CỘNG
                  </span>
                  {previewLoading && (
                    <span className="text-xs text-zinc-400">Đang cập nhật giá...</span>
                  )}
                </div>
                <span className="text-2xl sm:text-3xl font-black text-[#e50914] drop-shadow-[0_0_12px_rgba(229,9,20,0.5)]">
                  {displayTotalPrice.toLocaleString('vi-VN')} đ
                </span>
              </div>

              {/* Nút Đỏ Xác nhận & Thanh toán */}
              <div className="mt-4">
                <button
                  type="button"
                  disabled={submitting || isExpired || previewLoading}
                  onClick={handleConfirmAndPay}
                  className="w-full bg-[#e50914] hover:bg-[#b80710] active:scale-[0.99] text-white text-base sm:text-lg font-black tracking-wider uppercase py-4 rounded-full shadow-[0_4px_25px_rgba(229,9,20,0.5)] transition duration-200 cursor-pointer disabled:opacity-50 disabled:cursor-not-allowed flex items-center justify-center gap-2"
                >
                  {submitting ? (
                    <>
                      <Loader2 className="w-5 h-5 animate-spin" />
                      <span>Đang tạo đơn đặt vé...</span>
                    </>
                  ) : (
                    <span>XÁC NHẬN & THANH TOÁN</span>
                  )}
                </button>
              </div>
            </div>
          </div>
        )}
      </main>

      {/* 3. Floating Messenger Button */}
      <MessengerButton />
    </div>
  );
};

export default BookingAcceptPage;
