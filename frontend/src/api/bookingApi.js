import axiosClient from './axiosClient';

export const bookingApi = {
  // Lấy lịch sử đặt vé của người dùng đang đăng nhập
  getMyBookings: (params = {}) => {
    return axiosClient.get('/users/me/bookings', { params });
  },

  // Giữ ghế (tất cả hoặc không gì cả)
  holdSeats: ({ showId, seatIds, holderToken = null }) => {
    return axiosClient.post('/seat-holds', { showId, seatIds, holderToken });
  },

  // Nhả ghế đang giữ
  releaseSeats: ({ showId, holderToken, seatIds = null }) => {
    return axiosClient.post('/seat-holds/release', { showId, holderToken, seatIds });
  },

  // Xem trước giá (ghế + đồ ăn + khuyến mãi) từ backend
  previewBooking: ({ showId, holderToken, foods = [], promoCode = null }) => {
    return axiosClient.post('/bookings/preview', { showId, holderToken, foods, promoCode });
  },

  // Tạo đơn đặt vé PENDING
  createBooking: ({ showId, holderToken, foods = [], promoCode = null }) => {
    return axiosClient.post('/bookings', { showId, holderToken, foods, promoCode });
  },

  // Lấy chi tiết đơn đặt vé
  getBookingById: (bookingId) => {
    return axiosClient.get(`/bookings/${bookingId}`);
  },

  // Tạo thông tin chuyển khoản VietQR SePay cho đơn PENDING
  createBankTransfer: (bookingId) => {
    return axiosClient.post('/payments/bank-transfer', { bookingId });
  },

  // Hủy đơn PENDING (keepSeatHolds=true khi quay lại chỉnh sửa đơn, false khi thoát giữa chừng)
  cancelBooking: (bookingId, keepSeatHolds = false) => {
    return axiosClient.post(`/bookings/${bookingId}/cancel`, null, {
      params: { keepSeatHolds },
    });
  },

  // Xác nhận thanh toán trực tiếp cho đơn PENDING (chỉ ADMIN / STAFF)
  confirmManualPayment: (bookingId) => {
    return axiosClient.post('/payments/confirm-manual', { bookingId });
  },
};

export default bookingApi;
