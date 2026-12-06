package com.akashi.cinema;

import com.akashi.cinema.config.TimeConfig;
import com.akashi.cinema.entity.Movie;
import com.akashi.cinema.entity.Promotion;
import com.akashi.cinema.entity.Room;
import com.akashi.cinema.entity.Showtime;
import com.akashi.cinema.entity.User;
import com.akashi.cinema.enums.DiscountType;
import com.akashi.cinema.repository.*;
import com.akashi.cinema.security.JwtTokenProvider;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class BookingFlowIntegrationTest {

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
    private PromotionRepository promotionRepository;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private User customerUser;
    private User staffUser;
    private final List<Integer> createdShowIds = new ArrayList<>();
    private final List<Integer> createdPromoIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        customerUser = userRepository.findByEmail("customer@example.com").orElseThrow();
        staffUser = userRepository.findByEmail("staff@example.com").orElseThrow();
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

        for (Integer promoId : createdPromoIds) {
            jdbcTemplate.update("DELETE FROM promotions WHERE promo_id = ?", promoId);
        }
        createdPromoIds.clear();
    }

    private Showtime createFutureShowtime(BigDecimal multiplier) {
        Movie movie = movieRepository.findById(1).orElseThrow();
        Room room = roomRepository.findById(1).orElseThrow();
        LocalDateTime start = LocalDate.now(TimeConfig.VIETNAM_ZONE).plusDays(28).atTime(19, 0, 0);
        Showtime showtime = Showtime.builder()
                .movie(movie)
                .room(room)
                .startTime(start)
                .endTime(start.plusMinutes(135))
                .priceMultiplier(multiplier)
                .isActive(true)
                .build();
        Showtime saved = showtimeRepository.save(showtime);
        createdShowIds.add(saved.getShowId());
        return saved;
    }

    @Test
    @DisplayName("1. POST /api/seat-holds: Giữ ghế thành công, người khác giữ cùng ghế bị chặn 409 SEAT_UNAVAILABLE, nhả ghế thành công")
    void holdSeats_ConflictAndRelease_WorksCorrectly() throws Exception {
        Showtime showtime = createFutureShowtime(new BigDecimal("1.00"));
        Integer seat1Id = jdbcTemplate.queryForObject(
                "SELECT seat_id FROM seats WHERE room_id = 1 AND row_num = 1 AND col_num = 1", Integer.class);
        Integer seat2Id = jdbcTemplate.queryForObject(
                "SELECT seat_id FROM seats WHERE room_id = 1 AND row_num = 1 AND col_num = 2", Integer.class);

        String customerToken = jwtTokenProvider.generateToken(customerUser);
        String staffToken = jwtTokenProvider.generateToken(staffUser);

        // Chưa đăng nhập -> 401
        mockMvc.perform(post("/api/seat-holds")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"showId\":" + showtime.getShowId() + ",\"seatIds\":[" + seat1Id + "]}"))
                .andExpect(status().isUnauthorized());

        // 1. Customer giữ ghế seat1 & seat2 -> 201
        String holdResponse = mockMvc.perform(post("/api/seat-holds")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"showId\":" + showtime.getShowId() + ",\"seatIds\":[" + seat1Id + "," + seat2Id + "]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.holderToken").isNotEmpty())
                .andExpect(jsonPath("$.expiresAt").isNotEmpty())
                .andExpect(jsonPath("$.seats", hasSize(2)))
                .andExpect(jsonPath("$.seats[0].price").value(60000))
                .andReturn().getResponse().getContentAsString();

        String holderToken = JsonPath.read(holdResponse, "$.holderToken");

        // 2. Người khác cố giữ trùng seat2 -> 409 SEAT_UNAVAILABLE + conflictSeatIds chứa seat2
        mockMvc.perform(post("/api/seat-holds")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"showId\":" + showtime.getShowId() + ",\"seatIds\":[" + seat2Id + "]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SEAT_UNAVAILABLE"))
                .andExpect(jsonPath("$.details.conflictSeatIds", hasItem(seat2Id)));

        // 3. Nhả ghế bằng holderToken -> 204
        mockMvc.perform(post("/api/seat-holds/release")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"showId\":" + showtime.getShowId() + ",\"holderToken\":\"" + holderToken + "\"}"))
                .andExpect(status().isNoContent());

        // 4. Sau khi nhả, người khác giữ lại seat2 thành công -> 201
        mockMvc.perform(post("/api/seat-holds")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"showId\":" + showtime.getShowId() + ",\"seatIds\":[" + seat2Id + "]}"))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("2. POST /api/bookings/preview & POST /api/bookings: Tính giá, áp mã khuyến mãi và tạo đơn PENDING thành công")
    void previewAndCreateBooking_WithFoodsAndPromo_Success() throws Exception {
        Showtime showtime = createFutureShowtime(new BigDecimal("1.00"));
        Integer seat1Id = jdbcTemplate.queryForObject(
                "SELECT seat_id FROM seats WHERE room_id = 1 AND row_num = 1 AND col_num = 5", Integer.class);
        Integer foodId = jdbcTemplate.queryForObject(
                "SELECT food_id FROM foods WHERE is_available = 1 ORDER BY food_id ASC LIMIT 1", Integer.class);
        Long foodPrice = jdbcTemplate.queryForObject(
                "SELECT price FROM foods WHERE food_id = ?", Long.class, foodId);

        // Tạo mã khuyến mãi giảm 10%
        String promoCode = "TEST10" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
        Promotion promo = Promotion.builder()
                .code(promoCode)
                .discountType(DiscountType.PERCENT)
                .discountValue(10L)
                .minOrderValue(50000L)
                .expiryDate(LocalDateTime.now(TimeConfig.VIETNAM_ZONE).plusDays(5))
                .isActive(true)
                .build();
        promo = promotionRepository.save(promo);
        createdPromoIds.add(promo.getPromoId());

        String customerToken = jwtTokenProvider.generateToken(customerUser);

        // 1. Giữ ghế
        String holdResponse = mockMvc.perform(post("/api/seat-holds")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"showId\":" + showtime.getShowId() + ",\"seatIds\":[" + seat1Id + "]}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String holderToken = JsonPath.read(holdResponse, "$.holderToken");

        long expectedSubtotal = 60000L + foodPrice;
        long expectedDiscount = (expectedSubtotal * 10L) / 100L;
        long expectedTotal = expectedSubtotal - expectedDiscount;

        String bookingBody = """
                {
                  "showId": %d,
                  "holderToken": "%s",
                  "foods": [ { "foodId": %d, "quantity": 1 } ],
                  "promoCode": "%s"
                }
                """.formatted(showtime.getShowId(), holderToken, foodId, promoCode);

        // 2. Preview giá
        mockMvc.perform(post("/api/bookings/preview")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.seatSubtotal").value(60000))
                .andExpect(jsonPath("$.foodSubtotal").value(foodPrice))
                .andExpect(jsonPath("$.subtotal").value(expectedSubtotal))
                .andExpect(jsonPath("$.promoCode").value(promoCode))
                .andExpect(jsonPath("$.discountAmount").value(expectedDiscount))
                .andExpect(jsonPath("$.totalPrice").value(expectedTotal));

        // 3. Tạo đơn thật -> 201 PENDING + mã AKS...
        String createRes = mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.bookingId").isNumber())
                .andExpect(jsonPath("$.bookingCode", startsWith("AKS")))
                .andExpect(jsonPath("$.bookingStatus").value("PENDING"))
                .andExpect(jsonPath("$.channel").value("ONLINE"))
                .andExpect(jsonPath("$.discountAmount").value(expectedDiscount))
                .andExpect(jsonPath("$.totalPrice").value(expectedTotal))
                .andExpect(jsonPath("$.seats", hasSize(1)))
                .andExpect(jsonPath("$.foods", hasSize(1)))
                .andReturn().getResponse().getContentAsString();

        Integer bookingId = JsonPath.read(createRes, "$.bookingId");
        Integer boundCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM seat_holds WHERE booking_id = ?", Integer.class, bookingId);
        assertThat(boundCount).isEqualTo(1);

        // 4. GET /api/bookings/{id} bởi chủ đơn -> 200
        mockMvc.perform(get("/api/bookings/" + bookingId)
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingId").value(bookingId))
                .andExpect(jsonPath("$.bookingStatus").value("PENDING"));
    }

    @Test
    @DisplayName("3. POST /api/bookings: Mã khuyến mãi không hợp lệ trả 400 INVALID_PROMO, holderToken hết hạn trả 409")
    void createBooking_InvalidPromoAndExpiredHold_ReturnsErrors() throws Exception {
        Showtime showtime = createFutureShowtime(new BigDecimal("1.00"));
        Integer seat1Id = jdbcTemplate.queryForObject(
                "SELECT seat_id FROM seats WHERE room_id = 1 AND row_num = 1 AND col_num = 6", Integer.class);
        String customerToken = jwtTokenProvider.generateToken(customerUser);

        // Token không tồn tại -> 409 SEAT_HOLD_EXPIRED
        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"showId\":" + showtime.getShowId() + ",\"holderToken\":\"non-existent-token\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SEAT_HOLD_EXPIRED"));

        // Giữ ghế hợp lệ nhưng gửi mã khuyến mãi không tồn tại -> 400 INVALID_PROMO
        String holdRes = mockMvc.perform(post("/api/seat-holds")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"showId\":" + showtime.getShowId() + ",\"seatIds\":[" + seat1Id + "]}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String holderToken = JsonPath.read(holdRes, "$.holderToken");

        mockMvc.perform(post("/api/bookings/preview")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"showId\":" + showtime.getShowId() + ",\"holderToken\":\"" + holderToken + "\",\"promoCode\":\"KHONGTONTAI999\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PROMO"));
    }

    @Test
    @DisplayName("4. POST /api/bookings/{id}/cancel: keepSeatHolds=true giữ ghế để sửa đơn, keepSeatHolds=false nhả sạch ghế")
    void cancelPendingBooking_KeepOrReleaseSeatHolds_WorksCorrectly() throws Exception {
        Showtime showtime = createFutureShowtime(new BigDecimal("1.00"));
        Integer seat1Id = jdbcTemplate.queryForObject(
                "SELECT seat_id FROM seats WHERE room_id = 1 AND row_num = 1 AND col_num = 7", Integer.class);
        String customerToken = jwtTokenProvider.generateToken(customerUser);

        // 1. Giữ ghế và tạo đơn PENDING 1
        String holdRes = mockMvc.perform(post("/api/seat-holds")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"showId\":" + showtime.getShowId() + ",\"seatIds\":[" + seat1Id + "]}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String holderToken = JsonPath.read(holdRes, "$.holderToken");

        String bookingBody = "{\"showId\":" + showtime.getShowId() + ",\"holderToken\":\"" + holderToken + "\"}";
        String createRes1 = mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Integer bookingId1 = JsonPath.read(createRes1, "$.bookingId");

        // 2. Hủy đơn 1 với keepSeatHolds=true (quay lại chỉnh sửa đơn)
        mockMvc.perform(post("/api/bookings/" + bookingId1 + "/cancel?keepSeatHolds=true")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isNoContent());

        String status1 = jdbcTemplate.queryForObject(
                "SELECT booking_status FROM bookings WHERE booking_id = ?", String.class, bookingId1);
        assertThat(status1).isEqualTo("CANCELLED");

        Integer unboundHolds = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM seat_holds WHERE show_id = ? AND holder_token = ? AND booking_id IS NULL",
                Integer.class, showtime.getShowId(), holderToken);
        assertThat(unboundHolds).isEqualTo(1);

        // 3. Tạo lại đơn PENDING 2 từ chính ghế đang giữ đó -> thành công
        String createRes2 = mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Integer bookingId2 = JsonPath.read(createRes2, "$.bookingId");

        // 4. Hủy đơn 2 với keepSeatHolds=false (thoát giữa chừng) -> xóa sạch seat_holds
        mockMvc.perform(post("/api/bookings/" + bookingId2 + "/cancel?keepSeatHolds=false")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isNoContent());

        Integer remainingHolds = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM seat_holds WHERE show_id = ? AND holder_token = ?",
                Integer.class, showtime.getShowId(), holderToken);
        assertThat(remainingHolds).isEqualTo(0);
    }
}
