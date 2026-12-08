package com.akashi.cinema.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Truy vấn tổng hợp cho thống kê. Chỉ tính đơn PAID (BR-RPT-01).
 * Dùng SQL gốc vì là truy vấn gom nhóm chỉ đọc, không map về Entity.
 */
@Repository
public class ReportRepository {

    /** Thời điểm thanh toán thành công đầu tiên của từng đơn. */
    private static final String PAID_AT_SUBQUERY =
            "(SELECT booking_id, MIN(paid_at) AS paid_at FROM payments " +
            "WHERE payment_status = 'SUCCESS' AND paid_at IS NOT NULL GROUP BY booking_id)";

    private static final String FOOD_GROUP_CASE =
            "CASE " +
            "WHEN LOWER(f.category) LIKE '%combo%' OR LOWER(f.name) LIKE '%combo%' THEN 'COMBO' " +
            "WHEN LOWER(f.category) LIKE '%bắp%' OR LOWER(f.category) LIKE '%popcorn%' OR LOWER(f.name) LIKE '%bắp%' THEN 'POPCORN' " +
            "WHEN LOWER(f.category) LIKE '%nước%' OR LOWER(f.category) LIKE '%drink%' OR LOWER(f.name) LIKE '%nước%' THEN 'DRINK' " +
            "ELSE 'OTHER' END";

    private final JdbcTemplate jdbcTemplate;

    public ReportRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** Cột: m, bookings, discount, total. */
    public List<Map<String, Object>> monthlyBookingTotals(LocalDateTime from, LocalDateTime to) {
        return jdbcTemplate.queryForList(
                "SELECT MONTH(p.paid_at) AS m, COUNT(*) AS bookings, " +
                "COALESCE(SUM(b.discount_amount), 0) AS discount, COALESCE(SUM(b.total_price), 0) AS total " +
                "FROM bookings b JOIN " + PAID_AT_SUBQUERY + " p ON p.booking_id = b.booking_id " +
                "WHERE b.booking_status = 'PAID' AND p.paid_at >= ? AND p.paid_at < ? " +
                "GROUP BY MONTH(p.paid_at)",
                from, to);
    }

    /** Cột: m, tickets, revenue. */
    public List<Map<String, Object>> monthlyTicketTotals(LocalDateTime from, LocalDateTime to) {
        return jdbcTemplate.queryForList(
                "SELECT MONTH(p.paid_at) AS m, COUNT(bs.booking_seat_id) AS tickets, " +
                "COALESCE(SUM(bs.price), 0) AS revenue " +
                "FROM bookings b JOIN " + PAID_AT_SUBQUERY + " p ON p.booking_id = b.booking_id " +
                "JOIN booking_seats bs ON bs.booking_id = b.booking_id " +
                "WHERE b.booking_status = 'PAID' AND p.paid_at >= ? AND p.paid_at < ? " +
                "GROUP BY MONTH(p.paid_at)",
                from, to);
    }

    /** Cột: m, grp (COMBO|POPCORN|DRINK|OTHER), revenue. */
    public List<Map<String, Object>> monthlyFoodTotals(LocalDateTime from, LocalDateTime to) {
        return jdbcTemplate.queryForList(
                "SELECT MONTH(p.paid_at) AS m, " + FOOD_GROUP_CASE + " AS grp, " +
                "COALESCE(SUM(bf.quantity * bf.unit_price), 0) AS revenue " +
                "FROM bookings b JOIN " + PAID_AT_SUBQUERY + " p ON p.booking_id = b.booking_id " +
                "JOIN booking_foods bf ON bf.booking_id = b.booking_id " +
                "JOIN foods f ON f.food_id = bf.food_id " +
                "WHERE b.booking_status = 'PAID' AND p.paid_at >= ? AND p.paid_at < ? " +
                "GROUP BY MONTH(p.paid_at), " + FOOD_GROUP_CASE,
                from, to);
    }

    /** Cột: dow (0 = Thứ 2 ... 6 = Chủ nhật), tickets, bookings. Theo ngày chiếu. */
    public List<Map<String, Object>> weekdayTotals(LocalDateTime from, LocalDateTime to) {
        return jdbcTemplate.queryForList(
                "SELECT WEEKDAY(s.start_time) AS dow, COUNT(bs.booking_seat_id) AS tickets, " +
                "COUNT(DISTINCT b.booking_id) AS bookings " +
                "FROM bookings b JOIN showtimes s ON s.show_id = b.show_id " +
                "JOIN booking_seats bs ON bs.booking_id = b.booking_id " +
                "WHERE b.booking_status = 'PAID' AND s.start_time >= ? AND s.start_time < ? " +
                "GROUP BY WEEKDAY(s.start_time)",
                from, to);
    }

    /** Cột: movie_id, title, poster_url, tickets, bookings, revenue. Xếp theo số vé giảm dần. */
    public List<Map<String, Object>> topMovies(LocalDateTime from, LocalDateTime to, int limit) {
        return jdbcTemplate.queryForList(
                "SELECT m.movie_id, m.title, m.poster_url, COUNT(bs.booking_seat_id) AS tickets, " +
                "COUNT(DISTINCT b.booking_id) AS bookings, COALESCE(SUM(bs.price), 0) AS revenue " +
                "FROM bookings b JOIN showtimes s ON s.show_id = b.show_id " +
                "JOIN movies m ON m.movie_id = s.movie_id " +
                "JOIN booking_seats bs ON bs.booking_id = b.booking_id " +
                "WHERE b.booking_status = 'PAID' AND s.start_time >= ? AND s.start_time < ? " +
                "GROUP BY m.movie_id, m.title, m.poster_url " +
                "ORDER BY tickets DESC, revenue DESC, m.movie_id ASC LIMIT ?",
                from, to, limit);
    }
}
