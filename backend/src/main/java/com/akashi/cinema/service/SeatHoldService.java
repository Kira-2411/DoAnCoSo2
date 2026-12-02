package com.akashi.cinema.service;

import com.akashi.cinema.config.TimeConfig;
import com.akashi.cinema.dto.request.SeatHoldReleaseRequest;
import com.akashi.cinema.dto.request.SeatHoldRequest;
import com.akashi.cinema.dto.response.SeatHoldResponse;
import com.akashi.cinema.entity.Seat;
import com.akashi.cinema.entity.SeatHold;
import com.akashi.cinema.entity.Showtime;
import com.akashi.cinema.exception.AppException;
import com.akashi.cinema.repository.BookingSeatRepository;
import com.akashi.cinema.repository.SeatHoldRepository;
import com.akashi.cinema.repository.SeatRepository;
import com.akashi.cinema.repository.ShowtimeRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class SeatHoldService {

    public static final int SEAT_HOLD_MINUTES = 5;
    public static final int MAX_SEATS_PER_BOOKING = 10;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final ShowtimeRepository showtimeRepository;
    private final SeatRepository seatRepository;
    private final BookingSeatRepository bookingSeatRepository;
    private final SeatHoldRepository seatHoldRepository;
    private final PricingService pricingService;

    public SeatHoldService(ShowtimeRepository showtimeRepository,
                           SeatRepository seatRepository,
                           BookingSeatRepository bookingSeatRepository,
                           SeatHoldRepository seatHoldRepository,
                           PricingService pricingService) {
        this.showtimeRepository = showtimeRepository;
        this.seatRepository = seatRepository;
        this.bookingSeatRepository = bookingSeatRepository;
        this.seatHoldRepository = seatHoldRepository;
        this.pricingService = pricingService;
    }

    @Transactional
    public SeatHoldResponse holdSeats(SeatHoldRequest request) {
        Showtime showtime = showtimeRepository.findByIdWithMovieAndRoom(request.getShowId())
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy suất chiếu"));

        LocalDateTime now = LocalDateTime.now(TimeConfig.VIETNAM_ZONE);
        if (!Boolean.TRUE.equals(showtime.getIsActive()) || !showtime.getStartTime().isAfter(now)) {
            throw new AppException(HttpStatus.BAD_REQUEST, "SHOWTIME_CLOSED", "Suất chiếu đã đóng hoặc đã bắt đầu");
        }

        // Loại bỏ seatId trùng lặp, giữ nguyên thứ tự
        List<Integer> uniqueSeatIds = new ArrayList<>(new LinkedHashSet<>(request.getSeatIds()));
        if (uniqueSeatIds.isEmpty() || uniqueSeatIds.size() > MAX_SEATS_PER_BOOKING) {
            throw new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Số lượng ghế phải từ 1 đến " + MAX_SEATS_PER_BOOKING + " ghế");
        }

        List<Seat> seats = seatRepository.findBySeatIdsWithType(uniqueSeatIds);
        if (seats.size() != uniqueSeatIds.size()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Có ghế không tồn tại trong hệ thống");
        }

        Integer roomId = showtime.getRoom().getRoomId();
        Map<Integer, Seat> seatById = new HashMap<>();
        for (Seat s : seats) {
            if (!Boolean.TRUE.equals(s.getIsActive()) || !s.getRoom().getRoomId().equals(roomId)) {
                throw new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                        "Ghế " + s.getFormattedLabel() + " không thuộc phòng chiếu hoặc đang tạm ngừng sử dụng");
            }
            seatById.put(s.getSeatId(), s);
        }

        String token = (request.getHolderToken() != null && !request.getHolderToken().isBlank())
                ? request.getHolderToken().trim()
                : generateHolderToken();

        // Nếu cùng holderToken chọn lại bộ ghế mới trên suất chiếu này, nhả các ghế cũ chưa gắn đơn
        if (request.getHolderToken() != null && !request.getHolderToken().isBlank()) {
            seatHoldRepository.deleteUnboundHoldsByShowIdAndToken(showtime.getShowId(), token);
        }

        // BR-HOLD-05: Xóa các hold đã hết hạn của đúng các ghế yêu cầu trước khi kiểm tra & chèn
        seatHoldRepository.deleteExpiredHoldsForSeats(showtime.getShowId(), uniqueSeatIds, now);
        seatHoldRepository.flush();

        // Kiểm tra ghế đã bán (booking_seats) và ghế đang bị người khác giữ (seat_holds còn hạn)
        Set<Integer> soldSeatIds = new HashSet<>(bookingSeatRepository.findSoldSeatIdsByShowId(showtime.getShowId()));
        List<SeatHold> existingHolds = seatHoldRepository.findByShowIdAndSeatIds(showtime.getShowId(), uniqueSeatIds);
        Map<Integer, SeatHold> existingHoldBySeatId = new HashMap<>();
        for (SeatHold h : existingHolds) {
            existingHoldBySeatId.put(h.getSeat().getSeatId(), h);
        }

        List<Integer> conflictSeatIds = new ArrayList<>();
        for (Integer seatId : uniqueSeatIds) {
            if (soldSeatIds.contains(seatId)) {
                conflictSeatIds.add(seatId);
                continue;
            }
            SeatHold existing = existingHoldBySeatId.get(seatId);
            if (existing != null && existing.getExpiresAt().isAfter(now)) {
                if (!token.equals(existing.getHolderToken()) || existing.getBooking() != null) {
                    conflictSeatIds.add(seatId);
                }
            }
        }

        // BR-HOLD-03: Tất cả hoặc không gì cả
        if (!conflictSeatIds.isEmpty()) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "SEAT_UNAVAILABLE",
                    "Một hoặc nhiều ghế bạn chọn đã có người giữ hoặc đã được đặt. Vui lòng chọn ghế khác.",
                    Map.of("conflictSeatIds", conflictSeatIds)
            );
        }

        LocalDateTime expiresAt = now.plusMinutes(SEAT_HOLD_MINUTES);
        List<SeatHold> savedHolds = new ArrayList<>();

        try {
            for (Integer seatId : uniqueSeatIds) {
                Seat seat = seatById.get(seatId);
                long price = pricingService.calculateSeatPrice(
                        seat.getSeatType() != null ? seat.getSeatType().getBasePrice() : 0L,
                        showtime.getPriceMultiplier()
                );

                SeatHold hold = existingHoldBySeatId.get(seatId);
                if (hold == null) {
                    hold = SeatHold.builder()
                            .showtime(showtime)
                            .seat(seat)
                            .holderToken(token)
                            .booking(null)
                            .price(price)
                            .expiresAt(expiresAt)
                            .createdAt(now)
                            .build();
                } else {
                    hold.setHolderToken(token);
                    hold.setPrice(price);
                    hold.setExpiresAt(expiresAt);
                }
                savedHolds.add(seatHoldRepository.save(hold));
            }
            seatHoldRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "SEAT_UNAVAILABLE",
                    "Ghế bạn chọn vừa có người khác đặt trước. Vui lòng chọn ghế khác.",
                    Map.of("conflictSeatIds", uniqueSeatIds)
            );
        }

        List<SeatHoldResponse.HeldSeatItem> seatItems = savedHolds.stream()
                .sorted(Comparator.comparing((SeatHold sh) -> sh.getSeat().getRowNum())
                        .thenComparing(sh -> sh.getSeat().getColNum()))
                .map(sh -> new SeatHoldResponse.HeldSeatItem(
                        sh.getSeat().getSeatId(),
                        sh.getSeat().getFormattedLabel(),
                        sh.getPrice()
                ))
                .toList();

        return new SeatHoldResponse(token, expiresAt, seatItems);
    }

    @Transactional
    public void releaseSeats(SeatHoldReleaseRequest request) {
        String token = request.getHolderToken().trim();
        if (request.getSeatIds() == null || request.getSeatIds().isEmpty()) {
            seatHoldRepository.deleteUnboundHoldsByShowIdAndToken(request.getShowId(), token);
        } else {
            seatHoldRepository.deleteUnboundHoldsByShowIdTokenAndSeats(request.getShowId(), token, request.getSeatIds());
        }
    }

    private String generateHolderToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        StringBuilder sb = new StringBuilder(64);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
