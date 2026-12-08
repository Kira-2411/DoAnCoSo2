package com.akashi.cinema.dto.response;

/**
 * Phân bố vé đã bán theo thứ trong tuần của ngày chiếu.
 * dayOfWeek: 1 = Thứ 2 ... 7 = Chủ nhật.
 */
public record WeekdayDistributionItemResponse(
        Integer dayOfWeek,
        String label,
        Long ticketCount,
        Long bookingCount,
        Double percent
) {
}
