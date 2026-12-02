import React, { useState, useEffect, useMemo } from 'react';
import { useNavigate } from 'react-router-dom';
import Header from '../../components/Header';
import MessengerButton from '../../components/MessengerButton';
import BookingStepper from '../../components/booking/BookingStepper';
import { useBooking } from '../../contexts/BookingContext';
import showtimeApi from '../../api/showtimeApi';
import {
  ChevronLeft,
  ChevronRight,
  ArrowRight,
  ArrowLeft,
  BarChart2,
  Calendar,
  Clock,
  Film,
  Loader2,
} from 'lucide-react';

const padZero = (n) => String(n).padStart(2, '0');

const toDateKey = (date) => {
  return `${date.getFullYear()}-${padZero(date.getMonth() + 1)}-${padZero(date.getDate())}`;
};

const toDateFormatted = (dateStr) => {
  if (!dateStr) return '';
  const parts = dateStr.split('-');
  if (parts.length !== 3) return dateStr;
  return `${parts[2]}/${parts[1]}/${parts[0]}`;
};

const getDayOfWeekText = (date) => {
  switch (date.getDay()) {
    case 0:
      return 'CN';
    case 1:
      return 'TH 2';
    case 2:
      return 'TH 3';
    case 3:
      return 'TH 4';
    case 4:
      return 'TH 5';
    case 5:
      return 'TH 6';
    case 6:
      return 'TH 7';
    default:
      return '';
  }
};

const formatTimeHHMM = (isoDateTime) => {
  if (!isoDateTime) return '';
  if (typeof isoDateTime === 'string' && isoDateTime.includes('T')) {
    return isoDateTime.split('T')[1].slice(0, 5);
  }
  const d = new Date(isoDateTime);
  if (isNaN(d.getTime())) return '';
  return `${padZero(d.getHours())}:${padZero(d.getMinutes())}`;
};

const getTodayStart = () => {
  const now = new Date();
  now.setHours(0, 0, 0, 0);
  return now;
};

const BookingShowtimePage = () => {
  const navigate = useNavigate();
  const {
    selectedMovie,
    selectedDate,
    setSelectedDate,
    selectedShowtime,
    setSelectedShowtime,
  } = useBooking();

  const today = useMemo(() => getTodayStart(), []);
  const [windowStartDate, setWindowStartDate] = useState(() => {
    if (selectedDate) {
      const parsed = new Date(`${selectedDate}T00:00:00`);
      if (!isNaN(parsed.getTime()) && parsed >= getTodayStart()) {
        return parsed;
      }
    }
    return getTodayStart();
  });

  const [showtimes, setShowtimes] = useState([]);
  const [loading, setLoading] = useState(false);
  const [fetchError, setFetchError] = useState('');
  const [selectionError, setSelectionError] = useState('');

  // Danh sách 7 ngày liên tiếp bắt đầu từ windowStartDate
  const visibleDates = useMemo(() => {
    const list = [];
    for (let i = 0; i < 7; i++) {
      const d = new Date(windowStartDate);
      d.setDate(windowStartDate.getDate() + i);
      list.push({
        dateObj: d,
        dayOfWeek: getDayOfWeekText(d),
        dateNum: String(d.getDate()),
        fullDate: toDateKey(d),
        formatted: `${padZero(d.getDate())}/${padZero(d.getMonth() + 1)}/${d.getFullYear()}`,
      });
    }
    return list;
  }, [windowStartDate]);

  // Đảm bảo selectedDate hợp lệ (>= hôm nay)
  const activeDateStr = useMemo(() => {
    if (selectedDate) {
      const parsed = new Date(`${selectedDate}T00:00:00`);
      if (!isNaN(parsed.getTime()) && parsed >= today) {
        return selectedDate;
      }
    }
    return toDateKey(today);
  }, [selectedDate, today]);

  useEffect(() => {
    if (selectedDate !== activeDateStr) {
      setSelectedDate(activeDateStr);
    }
  }, [activeDateStr, selectedDate, setSelectedDate]);

  // Nhãn "Tháng MM - YYYY" theo ngày đang chọn
  const activeMonthLabel = useMemo(() => {
    const d = new Date(`${activeDateStr}T00:00:00`);
    if (isNaN(d.getTime())) return '';
    return `Tháng ${d.getMonth() + 1} - ${d.getFullYear()}`;
  }, [activeDateStr]);

  // Tải danh sách suất chiếu thật từ Backend theo ngày & phim đang chọn
  useEffect(() => {
    const movieId = selectedMovie?.movieId ?? selectedMovie?.id;
    if (!movieId || !activeDateStr) {
      setShowtimes([]);
      return;
    }

    let isMounted = true;

    const fetchShowtimes = async () => {
      try {
        setLoading(true);
        setFetchError('');
        const res = await showtimeApi.getShowtimes({
          date: activeDateStr,
          movieId,
        });
        const rawList = Array.isArray(res.data) ? res.data : [];

        // Chỉ giữ suất đang hoạt động (tránh hiện suất đã hủy khi đăng nhập bằng tài khoản Admin)
        const now = new Date();
        const normalized = rawList
          .filter((s) => s.isActive !== false)
          .map((s) => {
            const startHHMM = formatTimeHHMM(s.startTime);
            const endHHMM = formatTimeHHMM(s.endTime);
            const startObj = s.startTime ? new Date(s.startTime) : null;
            const isPast = startObj && !isNaN(startObj.getTime()) ? startObj <= now : false;
            const totalSeats = typeof s.totalSeats === 'number' ? s.totalSeats : 96;
            const availableSeats = typeof s.availableSeats === 'number' ? s.availableSeats : totalSeats;

            return {
              id: s.showId,
              showId: s.showId,
              movieId: s.movieId,
              movieTitle: s.movieTitle,
              roomId: s.roomId,
              room: s.roomName || `Phòng ${s.roomId}`,
              roomName: s.roomName || `Phòng ${s.roomId}`,
              startTimeIso: s.startTime,
              endTimeIso: s.endTime,
              startTime: startHHMM,
              endTime: endHHMM,
              time: `${startHHMM} - ${endHHMM}`,
              dateFormatted: toDateFormatted(activeDateStr),
              totalSeats,
              availableSeats,
              priceMultiplier: Number(s.priceMultiplier ?? 1.0),
              isPast,
            };
          })
          .sort((a, b) => (a.startTimeIso || '').localeCompare(b.startTimeIso || ''));

        if (!isMounted) return;
        setShowtimes(normalized);

        // Nếu suất chiếu đang lưu trong context không còn nằm trong danh sách ngày/phim này thì bỏ chọn
        if (selectedShowtime) {
          const stillExists = normalized.find(
            (slot) => Number(slot.id) === Number(selectedShowtime.id) && !slot.isPast
          );
          if (!stillExists) {
            setSelectedShowtime(null);
          }
        }
      } catch (err) {
        console.error('Lỗi khi tải suất chiếu:', err);
        if (isMounted) {
          setShowtimes([]);
          setFetchError(
            err.response?.data?.message || 'Không thể tải lịch chiếu lúc này. Vui lòng thử lại.'
          );
        }
      } finally {
        if (isMounted) {
          setLoading(false);
        }
      }
    };

    fetchShowtimes();

    return () => {
      isMounted = false;
    };
  }, [activeDateStr, selectedMovie?.id, selectedMovie?.movieId]);

  // Gom nhóm suất chiếu theo từng phòng
  const groupedByRoom = useMemo(() => {
    const map = new Map();
    showtimes.forEach((slot) => {
      const key = slot.roomId ?? slot.roomName;
      if (!map.has(key)) {
        map.set(key, {
          roomId: slot.roomId,
          roomName: slot.roomName,
          slots: [],
        });
      }
      map.get(key).slots.push(slot);
    });
    return Array.from(map.values()).sort((a, b) => (a.roomId || 0) - (b.roomId || 0));
  }, [showtimes]);

  const canShiftPrev = windowStartDate > today;

  const handleShiftDates = (deltaDays) => {
    const next = new Date(windowStartDate);
    next.setDate(windowStartDate.getDate() + deltaDays);
    if (next < today) {
      setWindowStartDate(today);
    } else {
      setWindowStartDate(next);
    }
  };

  const handleSelectDate = (d) => {
    setSelectedDate(d.fullDate);
    setSelectionError('');
  };

  const handleSelectSlot = (slot) => {
    if (slot.isPast || slot.availableSeats <= 0) return;
    setSelectedShowtime(slot);
    setSelectionError('');
  };

  const handleBack = () => {
    navigate('/booking');
  };

  const handleNext = () => {
    if (!selectedShowtime) {
      setSelectionError('Vui lòng chọn một suất chiếu trước khi tiếp tục.');
      return;
    }
    navigate('/booking/food');
  };

  const getSeatCountColor = (available, total) => {
    if (available <= 0) return 'text-red-500';
    if (total > 0 && available / total <= 0.2) return 'text-amber-400';
    return 'text-[#22c55e]';
  };

  return (
    <div className="min-h-screen bg-[#09090b] text-white flex flex-col pb-28">
      {/* 1. Header */}
      <Header />

      {/* 2. Stepper tiến trình (Bước 2 active) */}
      <BookingStepper currentStep={2} showTimer={false} />

      {/* Main Container */}
      <main className="max-w-6xl mx-auto px-4 w-full flex-1">
        {/* Navigation Bar: Quay lại & Tiếp theo */}
        <div className="flex items-center justify-between py-4 mb-6 gap-4">
          <button
            type="button"
            onClick={handleBack}
            className="inline-flex items-center gap-2 bg-zinc-800/80 hover:bg-zinc-700 active:scale-95 text-zinc-200 font-medium px-5 py-2.5 rounded-xl border border-zinc-700/60 transition cursor-pointer"
          >
            <ArrowLeft className="w-4 h-4" />
            <span>Quay lại</span>
          </button>

          {selectedMovie && (
            <div className="hidden md:flex items-center gap-2 text-xs bg-zinc-900/90 border border-zinc-800 px-4 py-2 rounded-full">
              <Film className="w-3.5 h-3.5 text-[#e50914]" />
              <span className="text-zinc-400">Phim đang chọn:</span>
              <span className="font-bold text-white truncate max-w-[260px]">
                {selectedMovie.title}
              </span>
            </div>
          )}

          <button
            type="button"
            onClick={handleNext}
            className={`inline-flex items-center gap-2 font-bold px-7 py-2.5 rounded-full transition-all duration-200 cursor-pointer ${
              selectedShowtime
                ? 'bg-[#e50914] hover:bg-[#b80710] active:scale-95 text-white shadow-[0_4px_20px_rgba(229,9,20,0.4)]'
                : 'bg-zinc-800 hover:bg-zinc-700 text-zinc-300'
            }`}
          >
            <span>Tiếp theo</span>
            <ArrowRight className="w-4 h-4 stroke-[2.5]" />
          </button>
        </div>

        {/* Nếu chưa chọn phim ở Bước 1 */}
        {!selectedMovie ? (
          <div className="py-16 px-6 text-center bg-zinc-900/50 border border-zinc-800 rounded-2xl space-y-4">
            <Film className="w-12 h-12 text-zinc-600 mx-auto" />
            <h2 className="text-lg font-bold text-white">Bạn chưa chọn phim</h2>
            <p className="text-sm text-zinc-400">
              Vui lòng quay lại Bước 1 để chọn bộ phim bạn muốn xem trước khi chọn suất chiếu.
            </p>
            <button
              type="button"
              onClick={handleBack}
              className="inline-flex items-center gap-2 bg-[#e50914] hover:bg-[#b80710] text-white font-bold px-6 py-2.5 rounded-full transition cursor-pointer"
            >
              <ArrowLeft className="w-4 h-4" />
              <span>Chọn phim ngay</span>
            </button>
          </div>
        ) : (
          <>
            {selectionError && (
              <div
                role="alert"
                className="mb-5 px-4 py-3 rounded-xl bg-red-950/40 border border-red-500/40 text-red-300 text-sm font-medium"
              >
                {selectionError}
              </div>
            )}

            {/* Content Layout: 2 Cột */}
            <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">
              {/* CỘT TRÁI: Lịch chiếu & Chọn ngày (8/12) */}
              <div className="lg:col-span-8 flex flex-col gap-6">
                {/* Header Lịch chiếu & Tháng */}
                <div className="flex items-center justify-between pb-2">
                  <h2 className="text-sm font-bold uppercase tracking-wider text-zinc-300">
                    LỊCH CHIẾU PHIM
                  </h2>
                  <div className="text-right">
                    <span className="text-sm font-bold text-[#e50914] border-b-2 border-[#e50914] pb-0.5">
                      {activeMonthLabel}
                    </span>
                  </div>
                </div>

                {/* Thanh chọn ngày trượt ngang (7 ngày thực tế) */}
                <div className="flex items-center gap-2 sm:gap-3">
                  {/* Nút lùi 7 ngày */}
                  <button
                    type="button"
                    onClick={() => handleShiftDates(-7)}
                    disabled={!canShiftPrev}
                    aria-label="Xem 7 ngày trước"
                    className={`w-10 h-14 sm:w-11 sm:h-16 rounded-xl bg-zinc-900 border border-zinc-800 flex items-center justify-center transition flex-shrink-0 ${
                      canShiftPrev
                        ? 'text-zinc-400 hover:border-zinc-700 hover:text-white cursor-pointer'
                        : 'text-zinc-700 opacity-50 cursor-not-allowed'
                    }`}
                  >
                    <ChevronLeft className="w-5 h-5" />
                  </button>

                  {/* Danh sách 7 ngày */}
                  <div className="flex items-center gap-2 sm:gap-3 flex-1 overflow-x-auto no-scrollbar py-1">
                    {visibleDates.map((d) => {
                      const isSelected = activeDateStr === d.fullDate;

                      return (
                        <button
                          key={d.fullDate}
                          type="button"
                          onClick={() => handleSelectDate(d)}
                          className={`flex-1 min-w-[56px] sm:min-w-[68px] h-14 sm:h-16 rounded-2xl flex flex-col items-center justify-center transition-all duration-200 select-none cursor-pointer ${
                            isSelected
                              ? 'bg-[#e50914] text-white shadow-[0_0_20px_rgba(229,9,20,0.6)] font-bold scale-105'
                              : 'bg-zinc-900/90 text-zinc-400 border border-zinc-800/80 hover:border-zinc-700 hover:text-white'
                          }`}
                        >
                          <span className="text-[11px] sm:text-xs font-medium tracking-wide">
                            {d.dayOfWeek}
                          </span>
                          <span className="text-base sm:text-lg font-black mt-0.5">
                            {d.dateNum}
                          </span>
                        </button>
                      );
                    })}
                  </div>

                  {/* Nút tiến 7 ngày */}
                  <button
                    type="button"
                    onClick={() => handleShiftDates(7)}
                    aria-label="Xem 7 ngày tiếp theo"
                    className="w-10 h-14 sm:w-11 sm:h-16 rounded-xl bg-zinc-900 border border-zinc-800 hover:border-zinc-700 flex items-center justify-center text-zinc-400 hover:text-white transition flex-shrink-0 cursor-pointer"
                  >
                    <ChevronRight className="w-5 h-5" />
                  </button>
                </div>

                {/* Danh sách suất chiếu theo từng phòng (Dữ liệu thật) */}
                <div className="mt-2 flex flex-col gap-6">
                  {loading ? (
                    <div className="py-12 flex flex-col items-center justify-center text-zinc-400 bg-zinc-900/40 border border-zinc-800/80 rounded-2xl gap-3">
                      <Loader2 className="w-7 h-7 animate-spin text-[#e50914]" />
                      <span className="text-sm">Đang tải lịch chiếu...</span>
                    </div>
                  ) : fetchError ? (
                    <div
                      role="alert"
                      className="py-8 px-6 text-center bg-red-950/30 border border-red-800/50 rounded-2xl text-red-300 text-sm"
                    >
                      {fetchError}
                    </div>
                  ) : groupedByRoom.length === 0 ? (
                    <div className="py-12 px-6 text-center bg-zinc-900/40 border border-zinc-800/80 rounded-2xl space-y-2">
                      <Calendar className="w-10 h-10 text-zinc-600 mx-auto" />
                      <p className="text-base font-bold text-white">
                        Chưa có suất chiếu cho ngày {toDateFormatted(activeDateStr)}
                      </p>
                      <p className="text-xs sm:text-sm text-zinc-400">
                        Vui lòng chọn ngày khác trên thanh lịch chiếu để xem các suất chiếu còn mở bán.
                      </p>
                    </div>
                  ) : (
                    groupedByRoom.map((room) => (
                      <div key={room.roomId ?? room.roomName} className="flex flex-col gap-3">
                        <h3 className="font-extrabold text-base text-zinc-200">
                          {room.roomName}
                        </h3>

                        <div className="flex flex-wrap gap-3 sm:gap-4">
                          {room.slots.map((slot) => {
                            const isSelected = Number(selectedShowtime?.id) === Number(slot.id);
                            const isDisabled = slot.isPast || slot.availableSeats <= 0;

                            return (
                              <button
                                key={slot.id}
                                type="button"
                                disabled={isDisabled}
                                onClick={() => handleSelectSlot(slot)}
                                className={`w-40 sm:w-44 py-3 px-4 rounded-xl text-center border-2 transition-all duration-200 ${
                                  isDisabled
                                    ? 'border-zinc-800/60 bg-zinc-900/40 text-zinc-500 opacity-50 cursor-not-allowed'
                                    : isSelected
                                      ? 'border-[#e50914] bg-zinc-900 text-red-500 shadow-[0_0_20px_rgba(229,9,20,0.4)] ring-2 ring-red-500/30 cursor-pointer'
                                      : 'border-zinc-800 bg-zinc-900/70 text-zinc-300 hover:border-zinc-600 cursor-pointer'
                                }`}
                              >
                                <div className="font-black text-sm tracking-wide">
                                  {slot.time}
                                </div>
                                <div className="text-xs font-semibold text-zinc-400 mt-1 flex items-center justify-center gap-1">
                                  {slot.isPast ? (
                                    <span>Đã qua giờ</span>
                                  ) : slot.availableSeats <= 0 ? (
                                    <span className="text-red-400">Hết ghế</span>
                                  ) : (
                                    <span>{slot.availableSeats}/{slot.totalSeats} ghế trống</span>
                                  )}
                                </div>
                              </button>
                            );
                          })}
                        </div>
                      </div>
                    ))
                  )}
                </div>
              </div>

              {/* CỘT PHẢI: Theo dõi phòng thời gian thực (4/12 - Dữ liệu thật từ DB) */}
              <div className="lg:col-span-4 flex flex-col gap-4 bg-zinc-900/40 border border-zinc-800/80 rounded-2xl p-6 backdrop-blur-sm">
                <div className="flex items-center gap-2 text-[#e50914] font-extrabold text-base tracking-wider">
                  <BarChart2 className="w-5 h-5" />
                  <span>THEO DÕI PHÒNG</span>
                </div>

                {loading ? (
                  <div className="py-6 flex items-center justify-center text-zinc-400 gap-2 text-xs">
                    <Loader2 className="w-4 h-4 animate-spin text-[#e50914]" />
                    <span>Đang cập nhật tình trạng ghế...</span>
                  </div>
                ) : showtimes.length === 0 ? (
                  <div className="py-4 text-xs sm:text-sm text-zinc-400 flex items-center gap-2">
                    <Clock className="w-4 h-4 text-zinc-500 flex-shrink-0" />
                    <span>Không có suất chiếu nào trong ngày {toDateFormatted(activeDateStr)}.</span>
                  </div>
                ) : (
                  <div className="flex flex-col gap-3 divide-y divide-zinc-800/70 pt-1">
                    {showtimes.map((slot) => {
                      const isSelected = Number(selectedShowtime?.id) === Number(slot.id);
                      return (
                        <div
                          key={slot.id}
                          className="flex items-center justify-between pt-3 first:pt-0 gap-2"
                        >
                          <span
                            className={`text-sm font-medium ${
                              isSelected ? 'text-white font-bold' : 'text-zinc-400'
                            }`}
                          >
                            {slot.roomName} ( suất {slot.startTime} )
                          </span>
                          <span
                            className={`text-sm font-extrabold whitespace-nowrap ${getSeatCountColor(
                              slot.availableSeats,
                              slot.totalSeats
                            )} ${
                              isSelected ? 'drop-shadow-[0_0_8px_rgba(34,197,94,0.6)]' : ''
                            }`}
                          >
                            {slot.availableSeats}/{slot.totalSeats} ghế trống
                          </span>
                        </div>
                      );
                    })}
                  </div>
                )}

                <p className="text-xs italic text-zinc-500 mt-2">
                  * Dữ liệu cập nhật từ hệ thống theo ngày {toDateFormatted(activeDateStr)}
                </p>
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

export default BookingShowtimePage;
