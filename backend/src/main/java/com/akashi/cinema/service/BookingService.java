package com.akashi.cinema.service;

import com.akashi.cinema.config.TimeConfig;
import com.akashi.cinema.dto.request.BookingFoodItemRequest;
import com.akashi.cinema.dto.request.BookingPreviewRequest;
import com.akashi.cinema.dto.response.BookingPreviewResponse;
import com.akashi.cinema.dto.response.BookingResponse;
import com.akashi.cinema.dto.response.SeatHoldResponse;
import com.akashi.cinema.entity.*;
import com.akashi.cinema.enums.BookingChannel;
import com.akashi.cinema.enums.BookingStatus;
import com.akashi.cinema.enums.Role;
import com.akashi.cinema.exception.AppException;
import com.akashi.cinema.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class BookingService {

    private static final String BOOKING_CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final BookingRepository bookingRepository;
    private final BookingSeatRepository bookingSeatRepository;
    private final BookingFoodRepository bookingFoodRepository;
    private final ShowtimeRepository showtimeRepository;
    private final SeatHoldRepository seatHoldRepository;
    private final FoodRepository foodRepository;
    private final PromotionRepository promotionRepository;
    private final UserRepository userRepository;
    private final PricingService pricingService;

    public BookingService(BookingRepository bookingRepository,
                          BookingSeatRepository bookingSeatRepository,
                          BookingFoodRepository bookingFoodRepository,
                          ShowtimeRepository showtimeRepository,
                          SeatHoldRepository seatHoldRepository,
                          FoodRepository foodRepository,
                          PromotionRepository promotionRepository,
                          UserRepository userRepository,
                          PricingService pricingService) {
        this.bookingRepository = bookingRepository;
        this.bookingSeatRepository = bookingSeatRepository;
        this.bookingFoodRepository = bookingFoodRepository;
        this.showtimeRepository = showtimeRepository;
        this.seatHoldRepository = seatHoldRepository;
        this.foodRepository = foodRepository;
        this.promotionRepository = promotionRepository;
        this.userRepository = userRepository;
        this.pricingService = pricingService;
    }

    @Transactional(readOnly = true)
    public BookingPreviewResponse previewBooking(BookingPreviewRequest request) {
        LocalDateTime now = LocalDateTime.now(TimeConfig.VIETNAM_ZONE);
        ComputedBooking computed = computeBooking(request, now);

        return new BookingPreviewResponse(
                computed.showtime.getShowId(),
                computed.seatItems,
                computed.foodItems,
                computed.seatSubtotal,
                computed.foodSubtotal,
                computed.subtotal,
                computed.promotion != null ? computed.promotion.getCode() : null,
                computed.discountAmount,
                computed.totalPrice,
                computed.earliestExpiresAt
        );
    }

    @Transactional
    public BookingResponse createBooking(BookingPreviewRequest request, Integer currentUserId, Role currentRole) {
        LocalDateTime now = LocalDateTime.now(TimeConfig.VIETNAM_ZONE);
        ComputedBooking computed = computeBooking(request, now);

        if (!Boolean.TRUE.equals(computed.showtime.getIsActive()) || !computed.showtime.getStartTime().isAfter(now)) {
            throw new AppException(HttpStatus.BAD_REQUEST, "SHOWTIME_CLOSED", "Suất chiếu đã đóng hoặc đã bắt đầu");
        }

        User actor = userRepository.findById(currentUserId)
                .orElseThrow(() -> new AppException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Người dùng không tồn tại"));

        BookingChannel channel = (currentRole == Role.STAFF) ? BookingChannel.COUNTER : BookingChannel.ONLINE;
        String bookingCode = generateUniqueBookingCode();

        Booking booking = Booking.builder()
                .bookingCode(bookingCode)
                .user(channel == BookingChannel.ONLINE ? actor : null)
                .createdBy(channel == BookingChannel.COUNTER ? actor : null)
                .showtime(computed.showtime)
                .promotion(computed.promotion)
                .channel(channel)
                .discountAmount(computed.discountAmount)
                .totalPrice(computed.totalPrice)
                .bookingStatus(BookingStatus.PENDING)
                .expiresAt(computed.earliestExpiresAt)
                .bookingTime(now)
                .updatedAt(now)
                .build();

        Booking savedBooking = bookingRepository.save(booking);

        // Lưu các món ăn kèm đơn (BR-PRC-03: chốt đơn giá tại thời điểm tạo đơn)
        for (FoodWithQuantity fwq : computed.foodsToSave) {
            BookingFood bf = BookingFood.builder()
                    .booking(savedBooking)
                    .food(fwq.food)
                    .quantity(fwq.quantity)
                    .unitPrice(fwq.food.getPrice())
                    .build();
            bookingFoodRepository.save(bf);
        }

        // Gắn booking_id vào các seat_holds của đơn (BR-BOOK-04)
        for (SeatHold hold : computed.holds) {
            hold.setBooking(savedBooking);
            seatHoldRepository.save(hold);
        }

        return new BookingResponse(
                savedBooking.getBookingId(),
                savedBooking.getBookingCode(),
                computed.showtime.getShowId(),
                computed.showtime.getMovie() != null ? computed.showtime.getMovie().getTitle() : null,
                computed.showtime.getRoom() != null ? computed.showtime.getRoom().getRoomName() : null,
                computed.showtime.getStartTime(),
                computed.showtime.getEndTime(),
                savedBooking.getChannel().name(),
                savedBooking.getBookingStatus().name(),
                computed.seatItems,
                computed.foodItems,
                computed.seatSubtotal,
                computed.foodSubtotal,
                computed.subtotal,
                computed.promotion != null ? computed.promotion.getCode() : null,
                computed.discountAmount,
                computed.totalPrice,
                savedBooking.getExpiresAt(),
                savedBooking.getBookingTime()
        );
    }

    @Transactional(readOnly = true)
    public BookingResponse getBookingById(Integer bookingId, Integer currentUserId, Role currentRole) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy đơn đặt vé"));

        // BR-ROLE-02: Người dùng chỉ xem đơn của mình; truy cập đơn người khác trả 404
        boolean isPrivileged = currentRole == Role.ADMIN || currentRole == Role.STAFF;
        boolean isOwner = booking.getUser() != null && booking.getUser().getUserId().equals(currentUserId);
        if (!isPrivileged && !isOwner) {
            throw new AppException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy đơn đặt vé");
        }

        Showtime showtime = showtimeRepository.findByIdWithMovieAndRoom(booking.getShowtime().getShowId())
                .orElse(booking.getShowtime());

        List<BookingSeat> paidSeats = bookingSeatRepository.findByBookingIdsWithSeat(List.of(bookingId));
        List<SeatHoldResponse.HeldSeatItem> seatItems;
        if (!paidSeats.isEmpty()) {
            seatItems = paidSeats.stream()
                    .map(bs -> new SeatHoldResponse.HeldSeatItem(
                            bs.getSeat().getSeatId(),
                            bs.getSeat().getFormattedLabel(),
                            bs.getPrice()
                    ))
                    .toList();
        } else {
            List<SeatHold> holds = seatHoldRepository.findByBookingIdsWithSeat(List.of(bookingId));
            seatItems = holds.stream()
                    .map(sh -> new SeatHoldResponse.HeldSeatItem(
                            sh.getSeat().getSeatId(),
                            sh.getSeat().getFormattedLabel(),
                            sh.getPrice()
                    ))
                    .toList();
        }

        long seatSubtotal = seatItems.stream().mapToLong(SeatHoldResponse.HeldSeatItem::getPrice).sum();

        List<BookingFood> bookingFoods = bookingFoodRepository.findByBookingIdWithFood(bookingId);
        List<BookingPreviewResponse.FoodLineItem> foodItems = bookingFoods.stream()
                .map(bf -> new BookingPreviewResponse.FoodLineItem(
                        bf.getFood().getFoodId(),
                        bf.getFood().getName(),
                        bf.getQuantity(),
                        bf.getUnitPrice(),
                        bf.getUnitPrice() * bf.getQuantity()
                ))
                .toList();

        long foodSubtotal = foodItems.stream().mapToLong(BookingPreviewResponse.FoodLineItem::getLineTotal).sum();
        long subtotal = seatSubtotal + foodSubtotal;

        return new BookingResponse(
                booking.getBookingId(),
                booking.getBookingCode(),
                showtime.getShowId(),
                showtime.getMovie() != null ? showtime.getMovie().getTitle() : null,
                showtime.getRoom() != null ? showtime.getRoom().getRoomName() : null,
                showtime.getStartTime(),
                showtime.getEndTime(),
                booking.getChannel().name(),
                booking.getBookingStatus().name(),
                seatItems,
                foodItems,
                seatSubtotal,
                foodSubtotal,
                subtotal,
                booking.getPromotion() != null ? booking.getPromotion().getCode() : null,
                booking.getDiscountAmount(),
                booking.getTotalPrice(),
                booking.getExpiresAt(),
                booking.getBookingTime()
        );
    }

    @Transactional
    public void cancelPendingBooking(Integer bookingId, boolean keepSeatHolds, Integer currentUserId, Role currentRole) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy đơn đặt vé"));

        boolean isPrivileged = currentRole == Role.ADMIN || currentRole == Role.STAFF;
        boolean isOwner = booking.getUser() != null && booking.getUser().getUserId().equals(currentUserId);
        if (!isPrivileged && !isOwner) {
            throw new AppException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy đơn đặt vé");
        }

        if (booking.getBookingStatus() == BookingStatus.PAID) {
            throw new AppException(HttpStatus.CONFLICT, "BOOKING_ALREADY_PAID", "Đơn đặt vé đã thanh toán, không thể hủy");
        }
        if (booking.getBookingStatus() != BookingStatus.PENDING) {
            return;
        }

        LocalDateTime now = LocalDateTime.now(TimeConfig.VIETNAM_ZONE);
        booking.setBookingStatus(BookingStatus.CANCELLED);
        booking.setUpdatedAt(now);
        bookingRepository.save(booking);

        if (keepSeatHolds) {
            List<SeatHold> holds = seatHoldRepository.findByBookingIdsWithSeat(List.of(bookingId));
            for (SeatHold hold : holds) {
                hold.setBooking(null);
                seatHoldRepository.save(hold);
            }
        } else {
            seatHoldRepository.deleteByBookingId(bookingId);
        }
    }

    private ComputedBooking computeBooking(BookingPreviewRequest request, LocalDateTime now) {
        Showtime showtime = showtimeRepository.findByIdWithMovieAndRoom(request.getShowId())
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy suất chiếu"));

        String token = request.getHolderToken().trim();
        List<SeatHold> activeHolds = seatHoldRepository.findActiveHoldsByShowIdAndToken(showtime.getShowId(), token, now)
                .stream()
                .filter(sh -> sh.getBooking() == null)
                .toList();

        // BR-BOOK-03: Phải có ít nhất 1 ghế đang giữ còn hạn thuộc đúng holderToken
        if (activeHolds.isEmpty()) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "SEAT_HOLD_EXPIRED",
                    "Thời gian giữ ghế đã hết hoặc bạn chưa chọn ghế. Vui lòng quay lại chọn ghế."
            );
        }

        List<SeatHoldResponse.HeldSeatItem> seatItems = new ArrayList<>();
        long seatSubtotal = 0L;
        LocalDateTime earliestExpiresAt = null;
        for (SeatHold hold : activeHolds) {
            seatItems.add(new SeatHoldResponse.HeldSeatItem(
                    hold.getSeat().getSeatId(),
                    hold.getSeat().getFormattedLabel(),
                    hold.getPrice()
            ));
            seatSubtotal += hold.getPrice();
            if (earliestExpiresAt == null || hold.getExpiresAt().isBefore(earliestExpiresAt)) {
                earliestExpiresAt = hold.getExpiresAt();
            }
        }

        // Gộp các foodId trùng nếu client gửi nhiều dòng giống nhau
        Map<Integer, Integer> qtyByFoodId = new LinkedHashMap<>();
        if (request.getFoods() != null) {
            for (BookingFoodItemRequest item : request.getFoods()) {
                if (item == null || item.getFoodId() == null || item.getQuantity() == null || item.getQuantity() <= 0) {
                    continue;
                }
                int nextQty = qtyByFoodId.getOrDefault(item.getFoodId(), 0) + item.getQuantity();
                if (nextQty > 20) {
                    throw new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Số lượng mỗi món tối đa là 20");
                }
                qtyByFoodId.put(item.getFoodId(), nextQty);
            }
        }

        List<BookingPreviewResponse.FoodLineItem> foodItems = new ArrayList<>();
        List<FoodWithQuantity> foodsToSave = new ArrayList<>();
        long foodSubtotal = 0L;

        for (Map.Entry<Integer, Integer> entry : qtyByFoodId.entrySet()) {
            Food food = foodRepository.findById(entry.getKey())
                    .orElseThrow(() -> new AppException(HttpStatus.BAD_REQUEST, "FOOD_NOT_AVAILABLE",
                            "Món ăn không tồn tại"));
            if (!Boolean.TRUE.equals(food.getIsAvailable())) {
                throw new AppException(HttpStatus.BAD_REQUEST, "FOOD_NOT_AVAILABLE",
                        "Món \"" + food.getName() + "\" hiện đã ngừng bán");
            }
            int qty = entry.getValue();
            long lineTotal = food.getPrice() * qty;
            foodSubtotal += lineTotal;
            foodItems.add(new BookingPreviewResponse.FoodLineItem(
                    food.getFoodId(), food.getName(), qty, food.getPrice(), lineTotal
            ));
            foodsToSave.add(new FoodWithQuantity(food, qty));
        }

        long subtotal = seatSubtotal + foodSubtotal;

        // Kiểm tra mã khuyến mãi nếu có (BR-PROMO-01, BR-PROMO-02)
        Promotion promotion = null;
        long discountAmount = 0L;
        if (request.getPromoCode() != null && !request.getPromoCode().trim().isEmpty()) {
            String code = request.getPromoCode().trim().toUpperCase();
            promotion = promotionRepository.findByCode(code)
                    .orElseThrow(() -> new AppException(HttpStatus.BAD_REQUEST, "INVALID_PROMO",
                            "Mã khuyến mãi không tồn tại"));
            if (!Boolean.TRUE.equals(promotion.getIsActive())) {
                throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_PROMO",
                        "Mã khuyến mãi đã ngừng áp dụng");
            }
            if (promotion.getExpiryDate() == null || !promotion.getExpiryDate().isAfter(now)) {
                throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_PROMO",
                        "Mã khuyến mãi đã hết hạn");
            }
            long minOrder = promotion.getMinOrderValue() != null ? promotion.getMinOrderValue() : 0L;
            if (subtotal < minOrder) {
                throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_PROMO",
                        String.format("Đơn hàng cần tối thiểu %,d đ để áp dụng mã %s", minOrder, promotion.getCode()));
            }
            discountAmount = pricingService.calculateDiscount(promotion, subtotal);
        }

        long totalPrice = pricingService.calculateTotalPrice(subtotal, discountAmount);

        return new ComputedBooking(
                showtime, activeHolds, seatItems, foodItems, foodsToSave,
                seatSubtotal, foodSubtotal, subtotal, promotion, discountAmount, totalPrice, earliestExpiresAt
        );
    }

    private String generateUniqueBookingCode() {
        for (int attempt = 0; attempt < 20; attempt++) {
            StringBuilder sb = new StringBuilder("AKS");
            for (int i = 0; i < 7; i++) {
                sb.append(BOOKING_CODE_ALPHABET.charAt(SECURE_RANDOM.nextInt(BOOKING_CODE_ALPHABET.length())));
            }
            String candidate = sb.toString();
            if (!bookingRepository.existsByBookingCode(candidate)) {
                return candidate;
            }
        }
        throw new AppException(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "Không thể tạo mã đơn hàng lúc này");
    }

    private record FoodWithQuantity(Food food, int quantity) {}

    private record ComputedBooking(
            Showtime showtime,
            List<SeatHold> holds,
            List<SeatHoldResponse.HeldSeatItem> seatItems,
            List<BookingPreviewResponse.FoodLineItem> foodItems,
            List<FoodWithQuantity> foodsToSave,
            long seatSubtotal,
            long foodSubtotal,
            long subtotal,
            Promotion promotion,
            long discountAmount,
            long totalPrice,
            LocalDateTime earliestExpiresAt
    ) {}
}
