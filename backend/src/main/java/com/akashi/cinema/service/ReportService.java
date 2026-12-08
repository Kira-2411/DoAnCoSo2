package com.akashi.cinema.service;

import com.akashi.cinema.dto.response.MonthlyRevenueItemResponse;
import com.akashi.cinema.dto.response.RevenueReportResponse;
import com.akashi.cinema.dto.response.TopMovieResponse;
import com.akashi.cinema.dto.response.WeekdayDistributionItemResponse;
import com.akashi.cinema.dto.response.WeekdayDistributionResponse;
import com.akashi.cinema.exception.AppException;
import com.akashi.cinema.repository.ReportRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class ReportService {

    private static final String[] WEEKDAY_LABELS = {"Thứ 2", "Thứ 3", "Thứ 4", "Thứ 5", "Thứ 6", "Thứ 7", "Chủ nhật"};
    private static final int MAX_TOP_LIMIT = 50;

    private final ReportRepository reportRepository;

    public ReportService(ReportRepository reportRepository) {
        this.reportRepository = reportRepository;
    }

    @Transactional(readOnly = true)
    public RevenueReportResponse getRevenue(String groupBy, Integer year) {
        if (groupBy != null && !"month".equalsIgnoreCase(groupBy)) {
            throw new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Hiện chỉ hỗ trợ groupBy=month");
        }
        int targetYear = year != null ? year : LocalDate.now().getYear();
        if (targetYear < 2000 || targetYear > 2100) {
            throw new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Năm không hợp lệ");
        }
        LocalDateTime from = LocalDate.of(targetYear, 1, 1).atStartOfDay();
        LocalDateTime to = from.plusYears(1);

        long[] bookings = new long[13];
        long[] discount = new long[13];
        long[] total = new long[13];
        long[] tickets = new long[13];
        long[] ticketRevenue = new long[13];
        long[] popcorn = new long[13];
        long[] drink = new long[13];
        long[] combo = new long[13];
        long[] other = new long[13];

        for (Map<String, Object> row : reportRepository.monthlyBookingTotals(from, to)) {
            int m = num(row.get("m")).intValue();
            bookings[m] = num(row.get("bookings"));
            discount[m] = num(row.get("discount"));
            total[m] = num(row.get("total"));
        }
        for (Map<String, Object> row : reportRepository.monthlyTicketTotals(from, to)) {
            int m = num(row.get("m")).intValue();
            tickets[m] = num(row.get("tickets"));
            ticketRevenue[m] = num(row.get("revenue"));
        }
        for (Map<String, Object> row : reportRepository.monthlyFoodTotals(from, to)) {
            int m = num(row.get("m")).intValue();
            long revenue = num(row.get("revenue"));
            switch (String.valueOf(row.get("grp"))) {
                case "POPCORN" -> popcorn[m] = revenue;
                case "DRINK" -> drink[m] = revenue;
                case "COMBO" -> combo[m] = revenue;
                default -> other[m] = revenue;
            }
        }

        List<MonthlyRevenueItemResponse> items = new ArrayList<>();
        long sBookings = 0, sDiscount = 0, sTotal = 0, sTickets = 0, sTicketRev = 0;
        long sPopcorn = 0, sDrink = 0, sCombo = 0, sOther = 0;
        for (int m = 1; m <= 12; m++) {
            items.add(new MonthlyRevenueItemResponse(m, total[m], ticketRevenue[m], popcorn[m], drink[m],
                    combo[m], other[m], discount[m], tickets[m], bookings[m]));
            sBookings += bookings[m];
            sDiscount += discount[m];
            sTotal += total[m];
            sTickets += tickets[m];
            sTicketRev += ticketRevenue[m];
            sPopcorn += popcorn[m];
            sDrink += drink[m];
            sCombo += combo[m];
            sOther += other[m];
        }
        MonthlyRevenueItemResponse totals = new MonthlyRevenueItemResponse(null, sTotal, sTicketRev, sPopcorn,
                sDrink, sCombo, sOther, sDiscount, sTickets, sBookings);
        return new RevenueReportResponse(targetYear, "month", items, totals);
    }

    @Transactional(readOnly = true)
    public WeekdayDistributionResponse getWeekdayDistribution(LocalDate fromDate, LocalDate toDate) {
        LocalDateTime[] range = toRange(fromDate, toDate);
        long[] tickets = new long[7];
        long[] bookings = new long[7];
        long totalTickets = 0;
        for (Map<String, Object> row : reportRepository.weekdayTotals(range[0], range[1])) {
            int dow = num(row.get("dow")).intValue();
            tickets[dow] = num(row.get("tickets"));
            bookings[dow] = num(row.get("bookings"));
            totalTickets += tickets[dow];
        }
        List<WeekdayDistributionItemResponse> items = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            double percent = totalTickets == 0 ? 0.0 : Math.round(tickets[i] * 1000.0 / totalTickets) / 10.0;
            items.add(new WeekdayDistributionItemResponse(i + 1, WEEKDAY_LABELS[i], tickets[i], bookings[i], percent));
        }
        return new WeekdayDistributionResponse(totalTickets, items);
    }

    @Transactional(readOnly = true)
    public List<TopMovieResponse> getTopMovies(LocalDate fromDate, LocalDate toDate, Integer limit) {
        LocalDateTime[] range = toRange(fromDate, toDate);
        int safeLimit = limit == null ? 10 : limit;
        if (safeLimit < 1 || safeLimit > MAX_TOP_LIMIT) {
            throw new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "limit phải từ 1 đến " + MAX_TOP_LIMIT);
        }
        List<TopMovieResponse> result = new ArrayList<>();
        for (Map<String, Object> row : reportRepository.topMovies(range[0], range[1], safeLimit)) {
            result.add(new TopMovieResponse(
                    num(row.get("movie_id")).intValue(),
                    (String) row.get("title"),
                    (String) row.get("poster_url"),
                    num(row.get("tickets")),
                    num(row.get("bookings")),
                    num(row.get("revenue"))));
        }
        return result;
    }

    /** [from 00:00, to + 1 ngày 00:00). Thiếu from/to thì lấy toàn bộ thời gian. */
    private LocalDateTime[] toRange(LocalDate fromDate, LocalDate toDate) {
        if (fromDate != null && toDate != null && toDate.isBefore(fromDate)) {
            throw new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Ngày kết thúc phải sau ngày bắt đầu");
        }
        LocalDateTime from = fromDate != null ? fromDate.atStartOfDay() : LocalDate.of(2000, 1, 1).atStartOfDay();
        LocalDateTime to = toDate != null ? toDate.plusDays(1).atStartOfDay() : LocalDate.of(2100, 1, 1).atStartOfDay();
        return new LocalDateTime[]{from, to};
    }

    private static Long num(Object value) {
        return value == null ? 0L : ((Number) value).longValue();
    }
}
