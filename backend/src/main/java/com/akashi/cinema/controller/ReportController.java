package com.akashi.cinema.controller;

import com.akashi.cinema.dto.response.RevenueReportResponse;
import com.akashi.cinema.dto.response.TopMovieResponse;
import com.akashi.cinema.dto.response.WeekdayDistributionResponse;
import com.akashi.cinema.service.ReportService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/reports")
@PreAuthorize("hasRole('ADMIN')")
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/revenue")
    public ResponseEntity<RevenueReportResponse> getRevenue(
            @RequestParam(name = "groupBy", required = false, defaultValue = "month") String groupBy,
            @RequestParam(name = "year", required = false) Integer year
    ) {
        return ResponseEntity.ok(reportService.getRevenue(groupBy, year));
    }

    @GetMapping("/weekday-distribution")
    public ResponseEntity<WeekdayDistributionResponse> getWeekdayDistribution(
            @RequestParam(name = "from", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(name = "to", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        return ResponseEntity.ok(reportService.getWeekdayDistribution(from, to));
    }

    @GetMapping("/top-movies")
    public ResponseEntity<List<TopMovieResponse>> getTopMovies(
            @RequestParam(name = "from", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(name = "to", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(name = "limit", required = false, defaultValue = "10") Integer limit
    ) {
        return ResponseEntity.ok(reportService.getTopMovies(from, to, limit));
    }
}
