package com.akashi.cinema;

import com.akashi.cinema.entity.User;
import com.akashi.cinema.repository.UserRepository;
import com.akashi.cinema.security.JwtTokenProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Kiểm thử thống kê trên database thật. Dữ liệu test nằm ở năm 2031 để không lẫn với dữ liệu khác,
 * và được dọn sạch sau mỗi test.
 */
@SpringBootTest(properties = {
        "akashi.cloudinary.cloud-name=test-cloud",
        "akashi.cloudinary.api-key=test-key",
        "akashi.cloudinary.api-secret=test-secret"
})
@AutoConfigureMockMvc
class ReportIntegrationTest {

    private static final String CODE_PREFIX = "RPTTEST";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    private String adminToken;

    @BeforeEach
    void setUp() {
        cleanup();
        adminToken = jwtTokenProvider.generateToken(userRepository.findByEmail("admin@example.com").orElseThrow());

        // Suất 1: Thứ 2 10/03/2031 (phim 1). Suất 2: Chủ nhật 11/05/2031 (phim 2).
        jdbc.update("INSERT INTO showtimes (movie_id, room_id, start_time, end_time, price_multiplier) VALUES " +
                "(1, 1, '2031-03-10 18:00:00', '2031-03-10 20:00:00', 1.00), " +
                "(2, 1, '2031-05-11 18:00:00', '2031-05-11 20:00:00', 1.00)");
        int show1 = showId("2031-03-10 18:00:00");
        int show2 = showId("2031-05-11 18:00:00");
        List<Integer> seats = jdbc.queryForList("SELECT seat_id FROM seats WHERE room_id = 1 ORDER BY seat_id LIMIT 5", Integer.class);

        // Đơn 1: PAID tháng 3, 2 vé 100.000, bắp 2x55.000, nước 1x30.000, combo 1x65.000, giảm 20.000 => 385.000
        int b1 = booking(CODE_PREFIX + "1", show1, "PAID", 20000, 385000);
        seat(b1, show1, seats.get(0), 100000);
        seat(b1, show1, seats.get(1), 100000);
        food(b1, 2, 2, 55000);
        food(b1, 3, 1, 30000);
        food(b1, 4, 1, 65000);
        payment(b1, 385000, "SUCCESS", "2031-03-10 10:00:00");

        // Đơn 2: PAID tháng 5, 1 vé 100.000 => 100.000
        int b2 = booking(CODE_PREFIX + "2", show2, "PAID", 0, 100000);
        seat(b2, show2, seats.get(2), 100000);
        payment(b2, 100000, "SUCCESS", "2031-05-11 09:00:00");

        // Đơn 3: CANCELLED, không được tính
        int b3 = booking(CODE_PREFIX + "3", show1, "CANCELLED", 0, 100000);
        seat(b3, show1, seats.get(3), 100000);
        payment(b3, 100000, "SUCCESS", "2031-03-10 11:00:00");
    }

    @AfterEach
    void tearDown() {
        cleanup();
    }

    private void cleanup() {
        String ids = "SELECT booking_id FROM bookings WHERE booking_code LIKE '" + CODE_PREFIX + "%'";
        jdbc.update("DELETE FROM payments WHERE booking_id IN (" + ids + ")");
        jdbc.update("DELETE FROM booking_foods WHERE booking_id IN (" + ids + ")");
        jdbc.update("DELETE FROM booking_seats WHERE booking_id IN (" + ids + ")");
        jdbc.update("DELETE FROM bookings WHERE booking_code LIKE '" + CODE_PREFIX + "%'");
        jdbc.update("DELETE FROM showtimes WHERE start_time >= '2031-01-01' AND start_time < '2032-01-01'");
    }

    private int showId(String start) {
        return jdbc.queryForObject("SELECT show_id FROM showtimes WHERE start_time = ?", Integer.class, start);
    }

    private int booking(String code, int showId, String status, long discount, long total) {
        jdbc.update("INSERT INTO bookings (booking_code, user_id, show_id, channel, discount_amount, total_price, booking_status) " +
                "VALUES (?, 3, ?, 'ONLINE', ?, ?, ?)", code, showId, discount, total, status);
        return jdbc.queryForObject("SELECT booking_id FROM bookings WHERE booking_code = ?", Integer.class, code);
    }

    private void seat(int bookingId, int showId, int seatId, long price) {
        jdbc.update("INSERT INTO booking_seats (booking_id, show_id, seat_id, price) VALUES (?, ?, ?, ?)",
                bookingId, showId, seatId, price);
    }

    private void food(int bookingId, int foodId, int qty, long unitPrice) {
        jdbc.update("INSERT INTO booking_foods (booking_id, food_id, quantity, unit_price) VALUES (?, ?, ?, ?)",
                bookingId, foodId, qty, unitPrice);
    }

    private void payment(int bookingId, long amount, String status, String paidAt) {
        jdbc.update("INSERT INTO payments (booking_id, payment_method, amount, payment_status, paid_at) " +
                "VALUES (?, 'CASH', ?, ?, ?)", bookingId, amount, status, paidAt);
    }

    @Test
    @DisplayName("1. GET /api/reports/revenue: doanh thu theo tháng, tách vé / bắp / nước / combo, bỏ đơn đã hủy")
    void revenue_ByMonth_BreaksDownCorrectly() throws Exception {
        mockMvc.perform(get("/api/reports/revenue").param("groupBy", "month").param("year", "2031")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.year", is(2031)))
                .andExpect(jsonPath("$.items", hasSize(12)))
                .andExpect(jsonPath("$.items[2].month", is(3)))
                .andExpect(jsonPath("$.items[2].totalRevenue", is(385000)))
                .andExpect(jsonPath("$.items[2].ticketRevenue", is(200000)))
                .andExpect(jsonPath("$.items[2].popcornRevenue", is(110000)))
                .andExpect(jsonPath("$.items[2].drinkRevenue", is(30000)))
                .andExpect(jsonPath("$.items[2].comboRevenue", is(65000)))
                .andExpect(jsonPath("$.items[2].discountTotal", is(20000)))
                .andExpect(jsonPath("$.items[2].ticketCount", is(2)))
                .andExpect(jsonPath("$.items[2].bookingCount", is(1)))
                .andExpect(jsonPath("$.items[4].totalRevenue", is(100000)))
                .andExpect(jsonPath("$.items[0].totalRevenue", is(0)))
                .andExpect(jsonPath("$.totals.totalRevenue", is(485000)))
                .andExpect(jsonPath("$.totals.ticketRevenue", is(300000)))
                .andExpect(jsonPath("$.totals.ticketCount", is(3)))
                .andExpect(jsonPath("$.totals.bookingCount", is(2)));
    }

    @Test
    @DisplayName("2. GET /api/reports/weekday-distribution: phân bố vé theo thứ của ngày chiếu")
    void weekdayDistribution_CountsByShowDay() throws Exception {
        mockMvc.perform(get("/api/reports/weekday-distribution").param("from", "2031-01-01").param("to", "2031-12-31")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalTickets", is(3)))
                .andExpect(jsonPath("$.items", hasSize(7)))
                .andExpect(jsonPath("$.items[0].label", is("Thứ 2")))
                .andExpect(jsonPath("$.items[0].ticketCount", is(2)))
                .andExpect(jsonPath("$.items[0].percent", is(66.7)))
                .andExpect(jsonPath("$.items[6].label", is("Chủ nhật")))
                .andExpect(jsonPath("$.items[6].ticketCount", is(1)))
                .andExpect(jsonPath("$.items[6].percent", is(33.3)))
                .andExpect(jsonPath("$.items[2].ticketCount", is(0)));
    }

    @Test
    @DisplayName("3. GET /api/reports/top-movies: xếp phim theo số vé bán ra")
    void topMovies_RankedByTickets() throws Exception {
        mockMvc.perform(get("/api/reports/top-movies").param("from", "2031-01-01").param("to", "2031-12-31").param("limit", "5")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].movieId", is(1)))
                .andExpect(jsonPath("$[0].ticketCount", is(2)))
                .andExpect(jsonPath("$[0].ticketRevenue", is(200000)))
                .andExpect(jsonPath("$[1].movieId", is(2)))
                .andExpect(jsonPath("$[1].ticketCount", is(1)));
    }

    @Test
    @DisplayName("4. Phân quyền: không token 401, khách 403, nhân viên 403")
    void reports_RequireAdmin() throws Exception {
        mockMvc.perform(get("/api/reports/revenue")).andExpect(status().isUnauthorized());

        User customer = userRepository.findByEmail("customer@example.com").orElseThrow();
        User staff = userRepository.findByEmail("staff@example.com").orElseThrow();
        mockMvc.perform(get("/api/reports/revenue")
                        .header("Authorization", "Bearer " + jwtTokenProvider.generateToken(customer)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/reports/top-movies")
                        .header("Authorization", "Bearer " + jwtTokenProvider.generateToken(staff)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("5. Tham số sai trả 400 VALIDATION_ERROR")
    void reports_InvalidParams_Return400() throws Exception {
        mockMvc.perform(get("/api/reports/revenue").param("groupBy", "day")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code", is("VALIDATION_ERROR")));
        mockMvc.perform(get("/api/reports/top-movies").param("limit", "0")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code", is("VALIDATION_ERROR")));
        mockMvc.perform(get("/api/reports/weekday-distribution").param("from", "abc")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());
    }
}
