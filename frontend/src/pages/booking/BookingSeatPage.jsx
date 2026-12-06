import React, { useState, useEffect, useMemo, useCallback } from 'react';
import { useNavigate } from 'react-router-dom';
import Header from '../../components/Header';
import MessengerButton from '../../components/MessengerButton';
import BookingStepper from '../../components/booking/BookingStepper';
import { useBooking } from '../../contexts/BookingContext';
import { useAuth } from '../../contexts/AuthContext';
import showtimeApi from '../../api/showtimeApi';
import bookingApi from '../../api/bookingApi';
import { ArrowLeft, ArrowRight, Loader2, RotateCcw, Calendar } from 'lucide-react';

const BookingSeatPage = () => {
  const navigate = useNavigate();
  const { user } = useAuth();
  const {
    selectedMovie,
    selectedShowtime,
    selectedSeats,
    setSelectedSeats,
    toggleSeat,
    seatTotal,
    holderToken,
    setHolderToken,
    setHoldExpiresAt,
    holdCountdown,
  } = useBooking();

  const [seats, setSeats] = useState([]);
  const [loading, setLoading] = useState(false);
  const [holding, setHolding] = useState(false);
  const [fetchError, setFetchError] = useState('');
  const [seatError, setSeatError] = useState('');

  const showtimeId = selectedShowtime?.showId ?? selectedShowtime?.id;

  const fetchSeats = useCallback(async () => {
    if (!showtimeId) {
      setSeats([]);
      return;
    }

    try {
      setLoading(true);
      setFetchError('');
      const res = await showtimeApi.getSeatsByShowtime(showtimeId, holderToken);
      const rawSeats = Array.isArray(res.data?.seats) ? res.data.seats : [];

      const normalized = rawSeats.map((s) => {
        const rowLetter = s.rowNum ? String.fromCharCode(64 + Number(s.rowNum)) : '';
        const code = s.label || `${rowLetter}${String(s.colNum || '').padStart(2, '0')}`;
        return {
          id: code,
          seatId: s.seatId,
          code,
          label: code,
          rowNum: Number(s.rowNum || 0),
          colNum: Number(s.colNum || 0),
          row: rowLetter,
          number: Number(s.colNum || 0),
          type: (s.seatType || 'STANDARD').toUpperCase(),
          peopleCount: Number(s.peopleCount || 1),
          price: Number(s.price || 0),
          status: (s.status || 'AVAILABLE').toUpperCase(),
          heldByMe: Boolean(s.heldByMe),
        };
      });

      setSeats(normalized);

      // Loại bỏ khỏi selectedSeats nếu có ghế vừa bị người khác giữ hoặc mua
      setSelectedSeats((prev) =>
        prev.filter((picked) => {
          const found = normalized.find((item) => item.seatId === picked.seatId);
          return found && (found.status === 'AVAILABLE' || found.heldByMe);
        })
      );
    } catch (err) {
      console.error('Lỗi khi tải sơ đồ ghế:', err);
      setSeats([]);
      setFetchError(
        err.response?.data?.message || 'Không thể tải sơ đồ ghế lúc này. Vui lòng thử lại.'
      );
    } finally {
      setLoading(false);
    }
  }, [showtimeId, setSelectedSeats]);

  useEffect(() => {
    fetchSeats();
  }, [fetchSeats]);

  // Gom ghế theo hàng (rowNum tăng dần), giữ nguyên cấu trúc y như mẫu (A-C Thường, D-F VIP, G Couple)
  const seatRows = useMemo(() => {
    const map = new Map();
    seats.forEach((seat) => {
      const key = seat.rowNum;
      if (!map.has(key)) {
        map.set(key, {
          rowNum: seat.rowNum,
          rowLetter: seat.row,
          isCoupleRow: seat.type === 'COUPLE',
          seats: [],
        });
      }
      const group = map.get(key);
      if (seat.type === 'COUPLE') {
        group.isCoupleRow = true;
      }
      group.seats.push(seat);
    });

    return Array.from(map.values())
      .sort((a, b) => a.rowNum - b.rowNum)
      .map((row) => ({
        ...row,
        seats: [...row.seats].sort((a, b) => a.colNum - b.colNum),
      }));
  }, [seats]);

  // Lấy giá thật từ DB cho từng loại ghế để hiển thị ở thanh chú thích
  const priceByType = useMemo(() => {
    const prices = {};
    seats.forEach((s) => {
      if (prices[s.type] === undefined) {
        prices[s.type] = s.price;
      }
    });
    return prices;
  }, [seats]);

  const handleSeatClick = (seat) => {
    if (seat.status === 'SOLD' || (seat.status === 'HELD' && !seat.heldByMe)) {
      return;
    }
    const result = toggleSeat(seat);
    if (result && !result.ok) {
      setSeatError(result.message);
    } else {
      setSeatError('');
    }
  };

  const handleBack = () => {
    navigate('/booking/food');
  };

  const handleNext = async () => {
    if (selectedSeats.length === 0) {
      setSeatError('Vui lòng chọn ít nhất 1 ghế ngồi trước khi tiếp tục.');
      return;
    }
    if (!user) {
      setSeatError('Vui lòng đăng nhập để giữ ghế và tiếp tục đặt vé.');
      navigate('/login', { state: { from: '/booking/seat' } });
      return;
    }
    if (holding) return;

    try {
      setHolding(true);
      setSeatError('');
      const seatIds = selectedSeats.map((s) => s.seatId).filter(Boolean);
      const res = await bookingApi.holdSeats({
        showId: showtimeId,
        seatIds,
        holderToken,
      });

      if (res.data?.holderToken) {
        setHolderToken(res.data.holderToken);
      }
      if (res.data?.expiresAt) {
        setHoldExpiresAt(res.data.expiresAt);
      }
      navigate('/booking/accept');
    } catch (err) {
      const msg =
        err.response?.data?.message || 'Không thể giữ ghế lúc này. Vui lòng thử lại.';
      setSeatError(msg);
      if (err.response?.status === 409) {
        fetchSeats();
      }
    } finally {
      setHolding(false);
    }
  };

  return (
    <div className="min-h-screen bg-[#09090b] text-white flex flex-col pb-28">
      {/* 1. Header */}
      <Header />

      {/* 2. Stepper tiến trình (Bước 4 active; đồng hồ chạy ngay khi chọn ghế đầu tiên) */}
      <BookingStepper currentStep={4} showTimer={holdCountdown > 0} />

      {/* Main Container */}
      <main className="max-w-6xl mx-auto px-4 w-full flex-1">
        {/* Navigation Bar: Quay lại & Tiếp theo */}
        <div className="flex items-center justify-between py-4 mb-3 gap-4">
          <button
            type="button"
            onClick={handleBack}
            className="inline-flex items-center gap-2 bg-zinc-800/80 hover:bg-zinc-700 active:scale-95 text-zinc-200 font-medium px-5 py-2.5 rounded-xl border border-zinc-700/60 transition cursor-pointer"
          >
            <ArrowLeft className="w-4 h-4" />
            <span>Quay lại</span>
          </button>

          {selectedShowtime && (
            <div className="hidden md:flex items-center gap-2 text-xs bg-zinc-900/90 border border-zinc-800 px-4 py-2 rounded-full">
              <span className="font-bold text-white truncate max-w-[200px]">
                {selectedMovie?.title || selectedShowtime.movieTitle}
              </span>
              <span className="text-zinc-600">•</span>
              <span className="text-zinc-300">{selectedShowtime.room}</span>
              <span className="text-zinc-600">•</span>
              <span className="text-[#e50914] font-bold">{selectedShowtime.time}</span>
            </div>
          )}

          <button
            type="button"
            disabled={holding}
            onClick={handleNext}
            className={`inline-flex items-center gap-2 font-bold px-7 py-2.5 rounded-full transition-all duration-200 cursor-pointer disabled:opacity-60 ${
              selectedSeats.length > 0
                ? 'bg-[#e50914] hover:bg-[#b80710] active:scale-95 text-white shadow-[0_4px_20px_rgba(229,9,20,0.4)]'
                : 'bg-zinc-800 hover:bg-zinc-700 text-zinc-300'
            }`}
          >
            {holding ? (
              <>
                <Loader2 className="w-4 h-4 animate-spin" />
                <span>Đang giữ ghế...</span>
              </>
            ) : (
              <>
                <span>Tiếp theo</span>
                <ArrowRight className="w-4 h-4 stroke-[2.5]" />
              </>
            )}
          </button>
        </div>

        {/* Nếu chưa chọn suất chiếu ở Bước 2 */}
        {!selectedShowtime ? (
          <div className="py-16 px-6 text-center bg-zinc-900/50 border border-zinc-800 rounded-2xl space-y-4 mt-4">
            <Calendar className="w-12 h-12 text-zinc-600 mx-auto" />
            <h2 className="text-lg font-bold text-white">Bạn chưa chọn suất chiếu</h2>
            <p className="text-sm text-zinc-400">
              Vui lòng quay lại Bước 2 để chọn suất chiếu trước khi chọn ghế ngồi.
            </p>
            <button
              type="button"
              onClick={() => navigate('/booking/showtime')}
              className="inline-flex items-center gap-2 bg-[#e50914] hover:bg-[#b80710] text-white font-bold px-6 py-2.5 rounded-full transition cursor-pointer"
            >
              <ArrowLeft className="w-4 h-4" />
              <span>Chọn suất chiếu ngay</span>
            </button>
          </div>
        ) : (
          <>
            {seatError && (
              <div
                role="alert"
                className="mb-4 px-4 py-3 rounded-xl bg-red-950/40 border border-red-500/40 text-red-300 text-sm font-medium"
              >
                {seatError}
              </div>
            )}

            {/* Legend Bar: Phân loại ghế + giá thật từ DB */}
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 pb-6 pt-1 text-xs sm:text-sm">
              <div className="flex items-center gap-6 flex-wrap">
                {/* Ghế Thường */}
                <div className="flex items-center gap-2">
                  <span className="w-4 h-4 rounded-md border-2 border-[#06b6d4] bg-transparent" />
                  <span className="text-zinc-300 font-medium">
                    Ghế Thường
                    {priceByType.STANDARD !== undefined && (
                      <span className="text-zinc-400 ml-1">
                        ({priceByType.STANDARD.toLocaleString('vi-VN')}đ)
                      </span>
                    )}
                  </span>
                </div>

                {/* Ghế VIP */}
                <div className="flex items-center gap-2">
                  <span className="w-4 h-4 rounded-md border-2 border-[#eab308] bg-transparent" />
                  <span className="text-zinc-300 font-medium">
                    Ghế VIP
                    {priceByType.VIP !== undefined && (
                      <span className="text-zinc-400 ml-1">
                        ({priceByType.VIP.toLocaleString('vi-VN')}đ)
                      </span>
                    )}
                  </span>
                </div>

                {/* Ghế Couple */}
                <div className="flex items-center gap-2">
                  <span className="w-4 h-4 rounded-md border-2 border-[#ec4899] bg-transparent" />
                  <span className="text-zinc-300 font-medium">
                    Ghế Couple
                    {priceByType.COUPLE !== undefined && (
                      <span className="text-zinc-400 ml-1">
                        ({priceByType.COUPLE.toLocaleString('vi-VN')}đ)
                      </span>
                    )}
                  </span>
                </div>
              </div>

              <div className="text-zinc-400 text-xs italic">
                Có thể chọn tối đa 10 ghế
              </div>
            </div>

            {/* Cinema Screen Curve */}
            <div className="w-full flex flex-col items-center justify-center my-6">
              <span className="text-xs sm:text-sm font-extrabold tracking-[0.25em] text-zinc-400 uppercase mb-2">
                MÀN HÌNH / SCREEN
              </span>
              <div className="w-3/4 max-w-2xl h-3 border-t-2 border-zinc-600 rounded-[50%] shadow-[0_-8px_15px_rgba(255,255,255,0.08)]" />
            </div>

            {/* Sơ đồ ma trận ghế ngồi thật từ Backend */}
            {loading ? (
              <div className="py-16 flex flex-col items-center justify-center text-zinc-400 gap-3">
                <Loader2 className="w-8 h-8 animate-spin text-[#e50914]" />
                <span className="text-sm">Đang tải sơ đồ ghế phòng chiếu...</span>
              </div>
            ) : fetchError ? (
              <div
                role="alert"
                className="py-12 px-6 text-center bg-red-950/30 border border-red-800/50 rounded-2xl space-y-3"
              >
                <p className="text-sm text-red-300 font-medium">{fetchError}</p>
                <button
                  type="button"
                  onClick={fetchSeats}
                  className="inline-flex items-center gap-2 bg-[#e50914] hover:bg-[#b80710] text-white text-xs font-bold px-5 py-2.5 rounded-xl transition cursor-pointer"
                >
                  <RotateCcw className="w-3.5 h-3.5" />
                  <span>Thử tải lại</span>
                </button>
              </div>
            ) : seatRows.length === 0 ? (
              <div className="py-12 text-center text-zinc-400 bg-zinc-900/40 border border-zinc-800/80 rounded-2xl">
                Phòng chiếu này chưa có cấu hình ghế ngồi.
              </div>
            ) : (
              <div className="w-full overflow-x-auto no-scrollbar py-4">
                <div className="min-w-[760px] flex flex-col items-center gap-2.5 mx-auto">
                  {seatRows.map((row) => (
                    <div
                      key={row.rowNum}
                      className={`flex items-center ${
                        row.isCoupleRow ? 'gap-3.5 mt-2' : 'gap-2'
                      }`}
                    >
                      {row.seats.map((seat) => {
                        const isSelected = selectedSeats.some(
                          (s) => (s.seatId ?? s.id) === seat.seatId
                        );
                        const isSold = seat.status === 'SOLD';
                        const isHeldByOther = seat.status === 'HELD' && !seat.heldByMe;
                        const isCouple = seat.type === 'COUPLE';
                        const isVip = seat.type === 'VIP';

                        const sizeClass = isCouple
                          ? 'w-24 h-9 text-xs'
                          : 'w-10 h-9 text-[11px]';

                        if (isSold) {
                          return (
                            <div
                              key={seat.seatId}
                              title={`${seat.code} - Đã bán`}
                              className={`${sizeClass} rounded-lg bg-zinc-800/80 border border-zinc-700/40 text-zinc-600 font-bold flex items-center justify-center cursor-not-allowed select-none`}
                            >
                              {seat.code}
                            </div>
                          );
                        }

                        if (isHeldByOther) {
                          return (
                            <div
                              key={seat.seatId}
                              title={`${seat.code} - Đang có người giữ`}
                              className={`${sizeClass} rounded-lg bg-amber-950/40 border border-amber-600/40 text-amber-400/70 font-bold flex items-center justify-center cursor-not-allowed select-none`}
                            >
                              {seat.code}
                            </div>
                          );
                        }

                        return (
                          <button
                            key={seat.seatId}
                            type="button"
                            onClick={() => handleSeatClick(seat)}
                            title={`${seat.code} - ${seat.price.toLocaleString('vi-VN')} đ`}
                            className={`${sizeClass} rounded-lg font-extrabold transition-all duration-150 flex items-center justify-center select-none cursor-pointer ${
                              isSelected
                                ? 'bg-[#22c55e] border-2 border-[#22c55e] text-black shadow-[0_0_12px_rgba(34,197,94,0.7)] scale-105'
                                : isCouple
                                ? 'border-2 border-[#ec4899] text-white hover:bg-pink-500/20'
                                : isVip
                                ? 'border-2 border-[#eab308] text-white hover:bg-yellow-500/20'
                                : 'border-2 border-[#06b6d4] text-white hover:bg-cyan-500/20'
                            }`}
                          >
                            {seat.code}
                          </button>
                        );
                      })}
                    </div>
                  ))}
                </div>
              </div>
            )}

            {/* Bottom Legend & Price Bar */}
            <div className="mt-8 pt-4 border-t border-zinc-800/80 flex flex-col sm:flex-row sm:items-center justify-between gap-4">
              {/* Trạng thái chọn / đang giữ / đã bán */}
              <div className="flex items-center gap-6 flex-wrap text-xs sm:text-sm">
                <div className="flex items-center gap-2">
                  <span className="w-4 h-4 rounded-md bg-[#22c55e] shadow-[0_0_8px_rgba(34,197,94,0.6)]" />
                  <span className="text-zinc-300 font-medium">Đang chọn</span>
                </div>
                <div className="flex items-center gap-2">
                  <span className="w-4 h-4 rounded-md bg-amber-950/60 border border-amber-600/50" />
                  <span className="text-zinc-400 font-medium">Đang giữ</span>
                </div>
                <div className="flex items-center gap-2">
                  <span className="w-4 h-4 rounded-md bg-zinc-800 border border-zinc-700/60" />
                  <span className="text-zinc-400 font-medium">Đã bán</span>
                </div>
              </div>

              {/* Tạm tính tiền ghế */}
              <div className="text-right">
                {selectedSeats.length > 0 && (
                  <span className="text-xs text-zinc-400 block mb-0.5">
                    Ghế đã chọn:{' '}
                    <span className="text-white font-bold">
                      {selectedSeats.map((s) => s.code).join(', ')}
                    </span>
                  </span>
                )}
                <span className="text-xs uppercase tracking-wider text-zinc-400 block font-semibold">
                  TẠM TÍNH
                </span>
                <span className="text-xl sm:text-2xl font-black text-[#eab308] drop-shadow-[0_0_10px_rgba(234,179,8,0.4)]">
                  {seatTotal.toLocaleString('vi-VN')} đ
                </span>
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

export default BookingSeatPage;
