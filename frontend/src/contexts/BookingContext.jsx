import React, { createContext, useContext, useState, useEffect, useCallback } from 'react';
import AkashiBap from '../assets/images/AkashiBap.png';
import AkashiBap2 from '../assets/images/AkashiBap2.png';
import AkashiCo from '../assets/images/AkashiCo.png';
import AkashiVui from '../assets/images/AkashiVui.png';
import AkashiImg from '../assets/images/Akashi.png';
import foodApi from '../api/foodApi';

const BookingContext = createContext(null);

export const getFoodImageByItem = (item) => {
  if (item?.img) return item.img;
  if (item?.image) return item.image;
  const cat = (item?.category || item?.categoryLabel || '').toLowerCase();
  const name = (item?.name || '').toLowerCase();

  if (cat.includes('bắp') || cat === 'popcorn' || name.includes('bắp')) {
    if (name.includes('phô mai')) return AkashiBap2;
    return AkashiBap;
  }
  if (cat.includes('nước') || cat === 'drink' || name.includes('nước')) {
    return AkashiCo;
  }
  if (cat.includes('combo') || name.includes('combo')) {
    if (name.includes('1 bắp 1 nước')) return AkashiImg;
    return AkashiVui;
  }
  return AkashiImg;
};

export const getFoodDescriptionByItem = (item) => {
  if (item?.description) return item.description;
  const cat = (item?.category || item?.categoryLabel || '').toLowerCase();
  const name = (item?.name || '').toLowerCase();

  if (cat.includes('combo') || name.includes('combo')) {
    if (name.includes('2 bắp')) {
      return '2 Bắp rang giòn rụm + 2 Nước ngọt ly lớn siêu tiết kiệm cho cặp đôi & nhóm bạn.';
    }
    return 'Combo bắp nước siêu tiết kiệm kèm trải nghiệm điện ảnh trọn vẹn.';
  }
  if (cat.includes('bắp') || cat === 'popcorn' || name.includes('bắp')) {
    if (name.includes('phô mai')) return 'Bắp rang lắc bột phô mai mặn mà béo ngậy.';
    return 'Bắp rang bơ đường truyền thống giòn rụm, thơm ngậy.';
  }
  if (cat.includes('nước') || cat === 'drink' || name.includes('nước')) {
    return 'Thức uống mát lạnh sảng khoái đánh tan cơn khát.';
  }
  return 'Món ăn kèm thơm ngon tại quầy bắp nước Akashi Cinema.';
};

export const normalizeFoodItem = (f) => {
  const rawCategory = (f.category || '').trim();
  const upperCat = rawCategory.toUpperCase();
  const lowerName = (f.name || '').toLowerCase();

  let categoryCode = 'COMBO';
  let categoryLabel = 'Combo';

  if (upperCat === 'COMBO' || upperCat.includes('COMBO') || lowerName.includes('combo')) {
    categoryCode = 'COMBO';
    categoryLabel = 'Combo';
  } else if (upperCat === 'POPCORN' || upperCat.includes('BẮP') || upperCat.includes('BAP') || lowerName.includes('bắp')) {
    categoryCode = 'POPCORN';
    categoryLabel = 'Bắp rang';
  } else if (upperCat === 'DRINK' || upperCat.includes('NƯỚC') || upperCat.includes('NUOC') || lowerName.includes('nước')) {
    categoryCode = 'DRINK';
    categoryLabel = 'Thức uống';
  } else {
    categoryCode = 'OTHER';
    categoryLabel = rawCategory || 'Món ngon';
  }

  return {
    id: String(f.foodId ?? f.id),
    foodId: Number(f.foodId ?? f.id),
    name: f.name,
    shortName: f.name,
    category: categoryCode,
    categoryLabel,
    price: Number(f.price || 0),
    image: getFoodImageByItem(f),
    img: f.img || null,
    isAvailable: f.isAvailable !== false,
    description: getFoodDescriptionByItem(f)
  };
};

export const BookingProvider = ({ children }) => {
  // Danh sách món ăn thật từ Database (không dùng mock data)
  const [foodsCatalog, setFoodsCatalog] = useState([]);
  const [loadingFoodsCatalog, setLoadingFoodsCatalog] = useState(true);
  const [foodsError, setFoodsError] = useState('');

  const refreshFoodsCatalog = useCallback(async () => {
    try {
      setLoadingFoodsCatalog(true);
      setFoodsError('');
      const res = await foodApi.getFoods();
      const rawList = Array.isArray(res.data) ? res.data : [];
      const availableList = rawList
        .filter((f) => f.isAvailable !== false)
        .map(normalizeFoodItem);
      setFoodsCatalog(availableList);
    } catch (err) {
      console.error('Lỗi khi tải danh mục bắp nước:', err);
      setFoodsError(
        err.response?.data?.message || 'Không thể tải danh sách đồ ăn lúc này. Vui lòng thử lại.'
      );
    } finally {
      setLoadingFoodsCatalog(false);
    }
  }, []);

  useEffect(() => {
    refreshFoodsCatalog();
  }, [refreshFoodsCatalog]);

  // Step 1: Phim đang chọn (mặc định chưa chọn phim nào)
  const [selectedMovie, setSelectedMovie] = useState(null);

  // Step 2: Ngày và Suất chiếu đang chọn (mặc định ngày hôm nay, chưa chọn suất)
  const [selectedDate, setSelectedDate] = useState(() => {
    const now = new Date();
    const yyyy = now.getFullYear();
    const mm = String(now.getMonth() + 1).padStart(2, '0');
    const dd = String(now.getDate()).padStart(2, '0');
    return `${yyyy}-${mm}-${dd}`;
  });
  const [selectedShowtime, setSelectedShowtime] = useState(null);

  // Step 3: Đồ ăn & Combo đã chọn (đồng bộ xuyên suốt giữa trang /food và luồng /booking)
  const [selectedFoods, setSelectedFoods] = useState({});

  // Step 4: Ghế đã chọn (mặc định chưa chọn ghế nào)
  const [selectedSeats, setSelectedSeats] = useState([]);

  // Step 5 & 6: Giữ ghế thật, khuyến mãi & đơn hàng thật từ Backend
  const [holderToken, setHolderToken] = useState(null);
  const [holdExpiresAt, setHoldExpiresAt] = useState(null);
  const [holdCountdown, setHoldCountdown] = useState(0);
  const [currentBooking, setCurrentBooking] = useState(null);
  const [appliedPromoCode, setAppliedPromoCode] = useState('');
  const [discountAmount, setDiscountAmount] = useState(0);

  // Xóa ghế & phiên giữ cũ khi người dùng đổi sang suất chiếu khác
  useEffect(() => {
    setSelectedSeats([]);
    setHolderToken(null);
    setHoldExpiresAt(null);
    setHoldCountdown(0);
    setCurrentBooking(null);
    setAppliedPromoCode('');
    setDiscountAmount(0);
  }, [selectedShowtime?.id]);

  // Bộ đếm lùi thời gian giữ ghế dựa trên holdExpiresAt (tự khởi động ngay khi chọn ghế đầu tiên)
  useEffect(() => {
    if (selectedSeats.length > 0 && !holdExpiresAt) {
      setHoldExpiresAt(new Date(Date.now() + 5 * 60 * 1000).toISOString());
    } else if (selectedSeats.length === 0 && !holderToken && !currentBooking && holdExpiresAt) {
      setHoldExpiresAt(null);
      setHoldCountdown(0);
    }
  }, [selectedSeats.length, holdExpiresAt, holderToken, currentBooking]);

  useEffect(() => {
    if (!holdExpiresAt) {
      setHoldCountdown(0);
      return;
    }

    const computeRemaining = () => {
      const targetMs = new Date(holdExpiresAt).getTime();
      if (isNaN(targetMs)) return 0;
      return Math.max(0, Math.floor((targetMs - Date.now()) / 1000));
    };

    setHoldCountdown(computeRemaining());
    const interval = setInterval(() => {
      setHoldCountdown(computeRemaining());
    }, 1000);
    return () => clearInterval(interval);
  }, [holdExpiresAt]);

  // Thao tác với ghế ngồi (trả về { ok, message } để UI hiển thị lỗi inline nếu vượt quá 10 ghế)
  const toggleSeat = (seat) => {
    const targetId = seat.seatId ?? seat.id;
    let exceededLimit = false;

    setSelectedSeats((prev) => {
      const exists = prev.some((s) => (s.seatId ?? s.id) === targetId);
      if (exists) {
        return prev.filter((s) => (s.seatId ?? s.id) !== targetId);
      }
      if (prev.length >= 10) {
        exceededLimit = true;
        return prev;
      }
      return [...prev, seat];
    });

    if (exceededLimit) {
      return { ok: false, message: 'Bạn chỉ có thể chọn tối đa 10 ghế trong một đơn đặt.' };
    }
    return { ok: true };
  };

  // Thao tác số lượng đồ ăn (nhận cả foodId kiểu số hoặc chuỗi)
  const updateFoodQuantity = (foodId, delta) => {
    const key = String(foodId);
    setSelectedFoods((prev) => {
      const current = prev[key] || 0;
      const next = Math.max(0, current + delta);
      if (next === 0) {
        const copy = { ...prev };
        delete copy[key];
        return copy;
      }
      return { ...prev, [key]: next };
    });
  };

  const clearFoods = () => {
    setSelectedFoods({});
  };

  // Tính tiền
  const seatTotal = selectedSeats.reduce((sum, seat) => sum + (seat.price || 0), 0);
  
  const foodTotal = Object.entries(selectedFoods).reduce((sum, [foodId, qty]) => {
    const item = foodsCatalog.find((f) => String(f.id) === String(foodId) || String(f.foodId) === String(foodId));
    return sum + (item ? item.price * qty : 0);
  }, 0);

  const foodTotalQuantity = Object.values(selectedFoods).reduce((sum, qty) => sum + qty, 0);

  const grandTotal = Math.max(0, seatTotal + foodTotal - discountAmount);

  const resetBooking = () => {
    setSelectedSeats([]);
    setSelectedFoods({});
    setHolderToken(null);
    setHoldExpiresAt(null);
    setHoldCountdown(0);
    setCurrentBooking(null);
    setAppliedPromoCode('');
    setDiscountAmount(0);
  };

  return (
    <BookingContext.Provider
      value={{
        selectedMovie,
        setSelectedMovie,
        selectedDate,
        setSelectedDate,
        selectedShowtime,
        setSelectedShowtime,
        selectedFoods,
        setSelectedFoods,
        updateFoodQuantity,
        clearFoods,
        selectedSeats,
        setSelectedSeats,
        toggleSeat,
        holderToken,
        setHolderToken,
        holdExpiresAt,
        setHoldExpiresAt,
        holdCountdown,
        setHoldCountdown,
        isHolding: Boolean(holderToken && holdCountdown > 0),
        currentBooking,
        setCurrentBooking,
        orderId: currentBooking?.bookingId ?? null,
        appliedPromoCode,
        setAppliedPromoCode,
        discountAmount,
        setDiscountAmount,
        seatTotal,
        foodTotal,
        foodTotalQuantity,
        grandTotal,
        resetBooking,
        DEFAULT_FOODS: foodsCatalog,
        foodsCatalog,
        loadingFoodsCatalog,
        foodsError,
        refreshFoodsCatalog
      }}
    >
      {children}
    </BookingContext.Provider>
  );
};

export const useBooking = () => {
  const context = useContext(BookingContext);
  if (!context) {
    throw new Error('useBooking phải được sử dụng bên trong BookingProvider');
  }
  return context;
};

