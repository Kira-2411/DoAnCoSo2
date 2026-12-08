package com.akashi.cinema.dto.response;

/**
 * Doanh thu của một tháng (BR-RPT-01, BR-RPT-02).
 * totalRevenue = ticketRevenue + popcornRevenue + drinkRevenue + comboRevenue + otherFoodRevenue - discountTotal
 */
public record MonthlyRevenueItemResponse(
        Integer month,
        Long totalRevenue,
        Long ticketRevenue,
        Long popcornRevenue,
        Long drinkRevenue,
        Long comboRevenue,
        Long otherFoodRevenue,
        Long discountTotal,
        Long ticketCount,
        Long bookingCount
) {
}
