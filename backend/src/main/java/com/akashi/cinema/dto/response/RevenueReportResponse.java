package com.akashi.cinema.dto.response;

import java.util.List;

public record RevenueReportResponse(
        Integer year,
        String groupBy,
        List<MonthlyRevenueItemResponse> items,
        MonthlyRevenueItemResponse totals
) {
}
