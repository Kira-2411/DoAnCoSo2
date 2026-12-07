package com.akashi.cinema;

import com.akashi.cinema.config.TimeConfig;
import com.akashi.cinema.entity.Movie;
import com.akashi.cinema.entity.Room;
import com.akashi.cinema.entity.Showtime;
import com.akashi.cinema.entity.User;
import com.akashi.cinema.repository.MovieRepository;
import com.akashi.cinema.repository.RoomRepository;
import com.akashi.cinema.repository.ShowtimeRepository;
import com.akashi.cinema.repository.UserRepository;
import com.akashi.cinema.security.JwtTokenProvider;
import com.akashi.cinema.service.EmailService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "akashi.sepay.bank-code=MB",
        "akashi.sepay.account-number=0987654321",
        "akashi.sepay.account-name=AKASHI TEST",
        "akashi.sepay.webhook-api-key=test-sepay-secret-key"
})
class PaymentIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private MovieRepository movieRepository;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private ShowtimeRepository showtimeRepository;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockBean
    private EmailService emailService;

    private User customerUser;
    private final List<Integer> createdShowIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        customerUser = userRepository.findByEmail("customer@example.com").orElseThrow();
    }

    @AfterEach
    void tearDown() {
        for (Integer showId : createdShowIds) {
            jdbcTemplate.update("DELETE FROM seat_holds WHERE show_id = ?", showId);
            jdbcTemplate.update("DELETE FROM booking_seats WHERE show_id = ?", showId);
            jdbcTemplate.update("DELETE FROM booking_foods WHERE booking_id IN (SELECT booking_id FROM bookings WHERE show_id = ?)", showId);
            jdbcTemplate.update("DELETE FROM payments WHERE booking_id IN (SELECT booking_id FROM bookings WHERE show_id = ?)", showId);
            jdbcTemplate.update("DELETE FROM bookings WHERE show_id = ?", showId);
            jdbcTemplate.update("DELETE FROM showtimes WHERE show_id = ?", showId);
        }
        createdShowIds.clear();
    }

    private Showtime createFutureShowtime() {
        Movie movie = movieRepository.findById(1).orElseThrow();
        Room room = roomRepository.findById(1).orElseThrow();
        LocalDateTime start = LocalDate.now(TimeConfig.VIETNAM_ZONE).plusDays(29).atTime(20, 0, 0);
        Showtime saved = showtimeRepository.save(Showtime.builder()
                .movie(movie)
                .room(room)
                .startTime(start)
                .endTime(start.plusMinutes(120))
                .priceMultiplier(new BigDecimal("1.00"))
                .isActive(true)
                .build());
        createdShowIds.add(saved.getShowId());
        return saved;
    }

    @Test
    @DisplayName("1. Tạo VietQR thanh toán -> Webhook SePay hợp lệ chuyển đơn sang PAID, tạo booking_seats, xóa seat_holds, idempotent")
    void bankTransferAndSepayWebhook_FullLifecycle_Success() throws Exception {
        Showtime showtime = createFutureShowtime();
        Integer seatId = jdbcTemplate.queryForObject(
                "SELECT seat_id FROM seats WHERE room_id = 1 AND row_num = 1 AND col_num = 3", Integer.class);
        String token = jwtTokenProvider.generateToken(customerUser);

        // 1. Giữ ghế
        String holdRes = mockMvc.perform(post("/api/seat-holds")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"showId\":" + showtime.getShowId() + ",\"seatIds\":[" + seatId + "]}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String holderToken = JsonPath.read(holdRes, "$.holderToken");

        // 2. Tạo đơn PENDING
        String bookingRes = mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"showId\":" + showtime.getShowId() + ",\"holderToken\":\"" + holderToken + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Integer bookingId = JsonPath.read(bookingRes, "$.bookingId");
        String bookingCode = JsonPath.read(bookingRes, "$.bookingCode");

        // 3. Tạo thông tin chuyển khoản VietQR
        mockMvc.perform(post("/api/payments/bank-transfer")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":" + bookingId + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingCode").value(bookingCode))
                .andExpect(jsonPath("$.amount").value(60000))
                .andExpect(jsonPath("$.bankCode").value("MB"))
                .andExpect(jsonPath("$.accountNumber").value("0987654321"))
                .andExpect(jsonPath("$.transferContent").value(bookingCode))
                .andExpect(jsonPath("$.qrUrl", containsString("https://qr.sepay.vn/img")));

        // 4. Gọi Webhook với sai API Key -> 401
        long txId = Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000_000L);
        String webhookPayload = """
                {
                  "id": %d,
                  "gateway": "MBBank",
                  "transactionDate": "2026-12-06 11:55:00",
                  "accountNumber": "0987654321",
                  "content": "Thanh toan ve phim %s",
                  "transferType": "in",
                  "transferAmount": 60000
                }
                """.formatted(txId, bookingCode.toLowerCase());

        mockMvc.perform(post("/api/payments/sepay/webhook")
                        .header("Authorization", "Apikey wrong-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(webhookPayload))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_WEBHOOK_AUTH"));

        // 5. Gọi Webhook với đúng API Key -> 200, đơn thành PAID, có booking_seats, xóa seat_holds
        mockMvc.perform(post("/api/payments/sepay/webhook")
                        .header("Authorization", "Apikey test-sepay-secret-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(webhookPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(get("/api/bookings/" + bookingId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingStatus").value("PAID"))
                .andExpect(jsonPath("$.seats[0].label").value("A03"));

        Integer soldCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM booking_seats WHERE booking_id = ?", Integer.class, bookingId);
        Integer remainingHolds = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM seat_holds WHERE booking_id = ?", Integer.class, bookingId);
        assertThat(soldCount).isEqualTo(1);
        assertThat(remainingHolds).isEqualTo(0);

        verify(emailService).sendBookingTicketEmail(
                eq("customer@example.com"), eq(bookingCode), anyString(), anyString(), anyString(), eq("A03"), eq(60000L)
        );

        // 6. Gọi lại Webhook cùng transaction_id -> idempotent, vẫn trả 200 không lỗi
        mockMvc.perform(post("/api/payments/sepay/webhook")
                        .header("Authorization", "Apikey test-sepay-secret-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(webhookPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    @DisplayName("2. BR-PAY-11: Chuyển sai số tiền (thiếu tiền) ghi nhận payment FAILED và không đổi đơn sang PAID")
    void sepayWebhook_WrongAmount_RecordsFailedAndKeepsPending() throws Exception {
        Showtime showtime = createFutureShowtime();
        Integer seatId = jdbcTemplate.queryForObject(
                "SELECT seat_id FROM seats WHERE room_id = 1 AND row_num = 1 AND col_num = 4", Integer.class);
        String token = jwtTokenProvider.generateToken(customerUser);

        String holdRes = mockMvc.perform(post("/api/seat-holds")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"showId\":" + showtime.getShowId() + ",\"seatIds\":[" + seatId + "]}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String holderToken = JsonPath.read(holdRes, "$.holderToken");

        String bookingRes = mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"showId\":" + showtime.getShowId() + ",\"holderToken\":\"" + holderToken + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Integer bookingId = JsonPath.read(bookingRes, "$.bookingId");
        String bookingCode = JsonPath.read(bookingRes, "$.bookingCode");

        long txId = Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000_000L);
        String wrongAmountPayload = """
                {
                  "id": %d,
                  "gateway": "MBBank",
                  "transactionDate": "2026-12-06 11:56:00",
                  "accountNumber": "0987654321",
                  "content": "%s",
                  "transferType": "in",
                  "transferAmount": 50000
                }
                """.formatted(txId, bookingCode);

        mockMvc.perform(post("/api/payments/sepay/webhook")
                        .header("Authorization", "Apikey test-sepay-secret-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(wrongAmountPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        String status = jdbcTemplate.queryForObject(
                "SELECT booking_status FROM bookings WHERE booking_id = ?", String.class, bookingId);
        String payStatus = jdbcTemplate.queryForObject(
                "SELECT payment_status FROM payments WHERE booking_id = ? ORDER BY payment_id DESC LIMIT 1",
                String.class, bookingId);
        assertThat(status).isEqualTo("PENDING");
        assertThat(payStatus).isEqualTo("FAILED");
    }

    @Test
    @DisplayName("3. POST /api/payments/confirm-manual: CUSTOMER bị chặn 403, ADMIN xác nhận thành công cập nhật PAID trong DB")
    void confirmManualPayment_OnlyAdminOrStaffAllowed_UpdatesDbToPaid() throws Exception {
        Showtime showtime = createFutureShowtime();
        Integer seatId = jdbcTemplate.queryForObject(
                "SELECT seat_id FROM seats WHERE room_id = 1 AND row_num = 1 AND col_num = 8", Integer.class);
        User adminUser = userRepository.findByEmail("admin@example.com").orElseThrow();

        String customerToken = jwtTokenProvider.generateToken(customerUser);
        String adminToken = jwtTokenProvider.generateToken(adminUser);

        // 1. Giữ ghế và tạo đơn PENDING
        String holdRes = mockMvc.perform(post("/api/seat-holds")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"showId\":" + showtime.getShowId() + ",\"seatIds\":[" + seatId + "]}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String holderToken = JsonPath.read(holdRes, "$.holderToken");

        String bookingRes = mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"showId\":" + showtime.getShowId() + ",\"holderToken\":\"" + holderToken + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Integer bookingId = JsonPath.read(bookingRes, "$.bookingId");

        // 2. CUSTOMER gọi confirm-manual -> 403 Forbidden (BR-ROLE-01)
        mockMvc.perform(post("/api/payments/confirm-manual")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":" + bookingId + "}"))
                .andExpect(status().isForbidden());

        // 3. ADMIN gọi confirm-manual -> 200 OK, đơn thành PAID, có booking_seats, xóa seat_holds
        mockMvc.perform(post("/api/payments/confirm-manual")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":" + bookingId + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.bookingStatus").value("PAID"));

        String status = jdbcTemplate.queryForObject(
                "SELECT booking_status FROM bookings WHERE booking_id = ?", String.class, bookingId);
        Integer soldCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM booking_seats WHERE booking_id = ?", Integer.class, bookingId);
        Integer remainingHolds = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM seat_holds WHERE booking_id = ?", Integer.class, bookingId);
        String payStatus = jdbcTemplate.queryForObject(
                "SELECT payment_status FROM payments WHERE booking_id = ? ORDER BY payment_id DESC LIMIT 1",
                String.class, bookingId);

        assertThat(status).isEqualTo("PAID");
        assertThat(soldCount).isEqualTo(1);
        assertThat(remainingHolds).isEqualTo(0);
        assertThat(payStatus).isEqualTo("SUCCESS");
    }
}
