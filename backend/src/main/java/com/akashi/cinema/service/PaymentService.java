package com.akashi.cinema.service;

import com.akashi.cinema.config.TimeConfig;
import com.akashi.cinema.dto.response.BankTransferResponse;
import com.akashi.cinema.entity.Booking;
import com.akashi.cinema.entity.BookingSeat;
import com.akashi.cinema.entity.Payment;
import com.akashi.cinema.entity.SeatHold;
import com.akashi.cinema.entity.Showtime;
import com.akashi.cinema.enums.BookingStatus;
import com.akashi.cinema.enums.PaymentMethod;
import com.akashi.cinema.enums.PaymentStatus;
import com.akashi.cinema.enums.Role;
import com.akashi.cinema.exception.AppException;
import com.akashi.cinema.repository.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);
    private static final Pattern BOOKING_CODE_PATTERN = Pattern.compile("AKS[A-Z0-9]{7}");
    private static final DateTimeFormatter SEPAY_DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter DISPLAY_SHOWTIME_FMT = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");

    private final PaymentRepository paymentRepository;
    private final BookingRepository bookingRepository;
    private final BookingSeatRepository bookingSeatRepository;
    private final SeatHoldRepository seatHoldRepository;
    private final ShowtimeRepository showtimeRepository;
    private final EmailService emailService;
    private final ObjectMapper objectMapper;

    private final String bankCode;
    private final String accountNumber;
    private final String accountName;
    private final String webhookApiKey;

    public PaymentService(PaymentRepository paymentRepository,
                          BookingRepository bookingRepository,
                          BookingSeatRepository bookingSeatRepository,
                          SeatHoldRepository seatHoldRepository,
                          ShowtimeRepository showtimeRepository,
                          EmailService emailService,
                          ObjectMapper objectMapper,
                          @Value("${akashi.sepay.bank-code:MB}") String bankCode,
                          @Value("${akashi.sepay.account-number:}") String accountNumber,
                          @Value("${akashi.sepay.account-name:AKASHI CINEMA}") String accountName,
                          @Value("${akashi.sepay.webhook-api-key:}") String webhookApiKey) {
        this.paymentRepository = paymentRepository;
        this.bookingRepository = bookingRepository;
        this.bookingSeatRepository = bookingSeatRepository;
        this.seatHoldRepository = seatHoldRepository;
        this.showtimeRepository = showtimeRepository;
        this.emailService = emailService;
        this.objectMapper = objectMapper;
        this.bankCode = bankCode;
        this.accountNumber = accountNumber;
        this.accountName = accountName;
        this.webhookApiKey = webhookApiKey;
    }

    @Transactional
    public BankTransferResponse createBankTransfer(Integer bookingId, Integer currentUserId, Role currentRole) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy đơn đặt vé"));

        boolean isPrivileged = currentRole == Role.ADMIN || currentRole == Role.STAFF;
        boolean isOwner = booking.getUser() != null && booking.getUser().getUserId().equals(currentUserId);
        if (!isPrivileged && !isOwner) {
            throw new AppException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy đơn đặt vé");
        }

        if (booking.getBookingStatus() == BookingStatus.PAID) {
            throw new AppException(HttpStatus.CONFLICT, "BOOKING_ALREADY_PAID", "Đơn đặt vé này đã được thanh toán");
        }
        if (booking.getBookingStatus() != BookingStatus.PENDING) {
            throw new AppException(HttpStatus.CONFLICT, "BOOKING_NOT_PENDING", "Đơn đặt vé không còn ở trạng thái chờ thanh toán");
        }

        LocalDateTime now = LocalDateTime.now(TimeConfig.VIETNAM_ZONE);
        if (booking.getExpiresAt() != null && !booking.getExpiresAt().isAfter(now)) {
            throw new AppException(HttpStatus.CONFLICT, "BOOKING_EXPIRED", "Đơn đặt vé đã hết hạn thanh toán");
        }

        if (accountNumber == null || accountNumber.isBlank()) {
            throw new AppException(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT_CONFIG_MISSING",
                    "Hệ thống chưa cấu hình tài khoản ngân hàng nhận thanh toán (SEPAY_ACCOUNT_NUMBER)");
        }

        // BR-PAY-01: Tại một thời điểm, mỗi đơn chỉ có tối đa một payment PENDING (tái sử dụng nếu đã có)
        Payment payment = paymentRepository
                .findFirstByBookingBookingIdAndPaymentStatusOrderByPaymentIdDesc(bookingId, PaymentStatus.PENDING)
                .orElseGet(() -> paymentRepository.save(Payment.builder()
                        .booking(booking)
                        .paymentMethod(PaymentMethod.BANK_TRANSFER)
                        .amount(booking.getTotalPrice())
                        .paymentStatus(PaymentStatus.PENDING)
                        .createdAt(now)
                        .build()));

        String transferContent = booking.getBookingCode();
        String qrUrl = buildSepayQrUrl(accountNumber, bankCode, booking.getTotalPrice(), transferContent);

        return new BankTransferResponse(
                payment.getPaymentId(),
                booking.getBookingId(),
                booking.getBookingCode(),
                booking.getTotalPrice(),
                bankCode,
                accountNumber,
                accountName,
                transferContent,
                qrUrl,
                payment.getPaymentStatus().name(),
                booking.getExpiresAt()
        );
    }

    @Transactional
    public void handleSepayWebhook(String authorizationHeader, String rawPayload) {
        // BR-PAY-06: Xác thực nguồn gửi qua API Key cấu hình trong biến môi trường
        if (webhookApiKey == null || webhookApiKey.isBlank()) {
            log.error("SePay webhook rejected: SEPAY_WEBHOOK_API_KEY is not configured");
            throw new AppException(HttpStatus.UNAUTHORIZED, "INVALID_WEBHOOK_AUTH", "Webhook chưa được cấu hình khóa xác thực");
        }
        if (!isValidApiKeyHeader(authorizationHeader, webhookApiKey)) {
            log.warn("SePay webhook rejected due to invalid Authorization header");
            throw new AppException(HttpStatus.UNAUTHORIZED, "INVALID_WEBHOOK_AUTH", "Khóa xác thực webhook không hợp lệ");
        }

        JsonNode root;
        try {
            root = objectMapper.readTree(rawPayload);
        } catch (Exception ex) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_PAYLOAD", "Dữ liệu webhook không đúng định dạng JSON");
        }

        // Chỉ xử lý giao dịch tiền vào ("in")
        String transferType = root.path("transferType").asText("");
        if (!"in".equalsIgnoreCase(transferType)) {
            log.info("Ignoring SePay webhook with transferType={}", transferType);
            return;
        }

        String transactionId = extractTransactionId(root);
        if (transactionId == null || transactionId.isBlank()) {
            log.warn("SePay webhook missing transaction id, ignoring");
            return;
        }

        // BR-PAY-08 (Idempotent): Đã xử lý transactionId này rồi -> không xử lý lại
        if (paymentRepository.existsByTransactionId(transactionId)) {
            log.info("Duplicate SePay webhook ignored for transactionId={}", transactionId);
            return;
        }

        long transferAmount = root.path("transferAmount").asLong(-1L);
        String content = root.path("content").asText("");
        String description = root.path("description").asText("");
        String codeField = root.path("code").asText("");

        // BR-PAY-07: Tìm booking_code (AKS...) không phân biệt hoa thường, bỏ khoảng trắng/ký tự phân cách
        String bookingCode = extractBookingCode(codeField, content, description);
        if (bookingCode == null) {
            log.info("SePay webhook transactionId={} contains no Akashi booking code, ignoring", transactionId);
            return;
        }

        // BR-BOOK-08: Khóa dòng đơn hàng (SELECT ... FOR UPDATE)
        Optional<Booking> bookingOpt = bookingRepository.findByBookingCodeForUpdate(bookingCode);
        if (bookingOpt.isEmpty()) {
            log.info("SePay webhook transactionId={} references unknown bookingCode={}", transactionId, bookingCode);
            return;
        }

        Booking booking = bookingOpt.get();
        LocalDateTime now = LocalDateTime.now(TimeConfig.VIETNAM_ZONE);
        LocalDateTime paidAt = parseTransactionDate(root.path("transactionDate").asText(""), now);

        // Kiểm tra điều kiện hoàn tất đơn theo BR-PAY-10 & BR-PAY-11
        boolean isPending = booking.getBookingStatus() == BookingStatus.PENDING;
        boolean isWithinDeadline = booking.getExpiresAt() == null || !now.isAfter(booking.getExpiresAt());
        boolean isExactAmount = transferAmount == booking.getTotalPrice();

        if (!isPending || !isWithinDeadline || !isExactAmount) {
            // BR-PAY-11: Ghi nhận giao dịch để đối soát hoàn tiền thủ công, KHÔNG đổi trạng thái đơn
            log.warn("SePay mismatch for bookingCode={}: status={}, inTime={}, expectedAmount={}, receivedAmount={}",
                    bookingCode, booking.getBookingStatus(), isWithinDeadline, booking.getTotalPrice(), transferAmount);

            Payment failedPayment = Payment.builder()
                    .booking(booking)
                    .paymentMethod(PaymentMethod.BANK_TRANSFER)
                    .amount(Math.max(0L, transferAmount))
                    .transactionId(transactionId)
                    .paymentStatus(PaymentStatus.FAILED)
                    .paidAt(paidAt)
                    .rawPayload(rawPayload)
                    .createdAt(now)
                    .build();
            paymentRepository.save(failedPayment);
            return;
        }

        // Mục 7.3: Hoàn tất đơn trong 1 transaction
        List<SeatHold> holds = seatHoldRepository.findByBookingIdsWithSeat(List.of(booking.getBookingId()));
        if (holds.isEmpty()) {
            log.warn("SePay webhook bookingCode={} has no active seat_holds left, recording FAILED payment", bookingCode);
            Payment failedPayment = Payment.builder()
                    .booking(booking)
                    .paymentMethod(PaymentMethod.BANK_TRANSFER)
                    .amount(transferAmount)
                    .transactionId(transactionId)
                    .paymentStatus(PaymentStatus.FAILED)
                    .paidAt(paidAt)
                    .rawPayload(rawPayload)
                    .createdAt(now)
                    .build();
            paymentRepository.save(failedPayment);
            return;
        }

        completePaidBooking(booking, holds, transferAmount, transactionId, paidAt, rawPayload, now);
        log.info("Booking {} marked PAID via SePay transactionId={}", bookingCode, transactionId);
    }

    @Transactional
    public void confirmManualPayment(Integer bookingId, Integer actorUserId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy đơn đặt vé"));

        if (booking.getBookingStatus() == BookingStatus.PAID) {
            return;
        }
        if (booking.getBookingStatus() != BookingStatus.PENDING) {
            throw new AppException(HttpStatus.CONFLICT, "BOOKING_NOT_PENDING", "Đơn đặt vé không còn ở trạng thái chờ thanh toán");
        }

        LocalDateTime now = LocalDateTime.now(TimeConfig.VIETNAM_ZONE);
        if (booking.getExpiresAt() != null && now.isAfter(booking.getExpiresAt())) {
            throw new AppException(HttpStatus.CONFLICT, "BOOKING_EXPIRED", "Đơn đặt vé đã hết hạn thanh toán");
        }

        List<SeatHold> holds = seatHoldRepository.findByBookingIdsWithSeat(List.of(booking.getBookingId()));
        if (holds.isEmpty()) {
            throw new AppException(HttpStatus.CONFLICT, "SEAT_HOLD_EXPIRED", "Ghế giữ cho đơn hàng này đã hết hạn");
        }

        String transactionId = "MANUAL-" + booking.getBookingCode() + "-" + actorUserId;
        String rawPayload = "{\"manualConfirmByUserId\":" + actorUserId + "}";
        completePaidBooking(booking, holds, booking.getTotalPrice(), transactionId, now, rawPayload, now);
        log.info("Booking {} manually marked PAID by userId={}", booking.getBookingCode(), actorUserId);
    }

    private void completePaidBooking(Booking booking,
                                     List<SeatHold> holds,
                                     long paidAmount,
                                     String transactionId,
                                     LocalDateTime paidAt,
                                     String rawPayload,
                                     LocalDateTime now) {
        // 1. Sao ghế sang booking_seats
        for (SeatHold hold : holds) {
            BookingSeat bookingSeat = BookingSeat.builder()
                    .booking(booking)
                    .showtime(booking.getShowtime())
                    .seat(hold.getSeat())
                    .price(hold.getPrice())
                    .build();
            bookingSeatRepository.save(bookingSeat);
        }

        // 2. Xóa seat_holds của đơn
        seatHoldRepository.deleteByBookingId(booking.getBookingId());

        // 3. Đổi trạng thái đơn sang PAID
        booking.setBookingStatus(BookingStatus.PAID);
        booking.setUpdatedAt(now);
        bookingRepository.save(booking);

        // 4. Cập nhật payment PENDING thành SUCCESS (hoặc tạo mới nếu chưa có)
        Payment payment = paymentRepository
                .findFirstByBookingBookingIdAndPaymentStatusOrderByPaymentIdDesc(booking.getBookingId(), PaymentStatus.PENDING)
                .orElseGet(() -> Payment.builder()
                        .booking(booking)
                        .paymentMethod(PaymentMethod.BANK_TRANSFER)
                        .amount(paidAmount)
                        .createdAt(now)
                        .build());
        payment.setAmount(paidAmount);
        payment.setTransactionId(transactionId);
        payment.setPaymentStatus(PaymentStatus.SUCCESS);
        payment.setPaidAt(paidAt);
        payment.setRawPayload(rawPayload);
        paymentRepository.save(payment);

        // 5. Sau khi commit transaction -> gửi email vé điện tử (lỗi mail không làm hỏng đơn)
        String bookingCode = booking.getBookingCode();
        String recipientEmail = booking.getUser() != null ? booking.getUser().getEmail() : null;
        Showtime showtime = showtimeRepository.findByIdWithMovieAndRoom(booking.getShowtime().getShowId())
                .orElse(booking.getShowtime());
        String movieTitle = showtime.getMovie() != null ? showtime.getMovie().getTitle() : "Phim chiếu rạp";
        String roomName = showtime.getRoom() != null ? showtime.getRoom().getRoomName() : "Phòng chiếu";
        String showtimeFormatted = showtime.getStartTime() != null
                ? showtime.getStartTime().format(DISPLAY_SHOWTIME_FMT)
                : "";
        String seatsText = holds.stream()
                .map(h -> h.getSeat().getFormattedLabel())
                .reduce((a, b) -> a + ", " + b)
                .orElse("");
        long paidTotal = booking.getTotalPrice();

        if (recipientEmail != null && !recipientEmail.isBlank()) {
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        emailService.sendBookingTicketEmail(
                                recipientEmail, bookingCode, movieTitle, roomName,
                                showtimeFormatted, seatsText, paidTotal
                        );
                    }
                });
            } else {
                emailService.sendBookingTicketEmail(
                        recipientEmail, bookingCode, movieTitle, roomName,
                        showtimeFormatted, seatsText, paidTotal
                );
            }
        }
    }

    private String buildSepayQrUrl(String acc, String bank, long amount, String des) {
        return "https://qr.sepay.vn/img?acc=" + URLEncoder.encode(acc.trim(), StandardCharsets.UTF_8)
                + "&bank=" + URLEncoder.encode(bank.trim(), StandardCharsets.UTF_8)
                + "&amount=" + amount
                + "&des=" + URLEncoder.encode(des.trim(), StandardCharsets.UTF_8);
    }

    private boolean isValidApiKeyHeader(String authHeader, String expectedKey) {
        if (authHeader == null || authHeader.isBlank()) {
            return false;
        }
        String trimmed = authHeader.trim();
        String providedKey;
        if (trimmed.regionMatches(true, 0, "Apikey ", 0, 7)) {
            providedKey = trimmed.substring(7).trim();
        } else if (trimmed.regionMatches(true, 0, "Bearer ", 0, 7)) {
            providedKey = trimmed.substring(7).trim();
        } else {
            return false;
        }
        return MessageDigest.isEqual(
                providedKey.getBytes(StandardCharsets.UTF_8),
                expectedKey.trim().getBytes(StandardCharsets.UTF_8)
        );
    }

    private String extractTransactionId(JsonNode root) {
        if (root.hasNonNull("id")) {
            return "SEPAY-" + root.get("id").asText();
        }
        if (root.hasNonNull("referenceCode") && !root.get("referenceCode").asText().isBlank()) {
            return "SEPAY-" + root.get("referenceCode").asText().trim();
        }
        return null;
    }

    private String extractBookingCode(String... sources) {
        for (String src : sources) {
            if (src == null || src.isBlank()) continue;
            String normalized = src.toUpperCase().replaceAll("[^A-Z0-9]", "");
            Matcher m = BOOKING_CODE_PATTERN.matcher(normalized);
            if (m.find()) {
                return m.group();
            }
        }
        return null;
    }

    private LocalDateTime parseTransactionDate(String dateStr, LocalDateTime fallback) {
        if (dateStr == null || dateStr.isBlank()) {
            return fallback;
        }
        try {
            return LocalDateTime.parse(dateStr.trim(), SEPAY_DATE_FMT);
        } catch (Exception ex) {
            return fallback;
        }
    }
}
