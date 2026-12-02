package com.akashi.cinema.controller;

import com.akashi.cinema.dto.request.SeatHoldReleaseRequest;
import com.akashi.cinema.dto.request.SeatHoldRequest;
import com.akashi.cinema.dto.response.SeatHoldResponse;
import com.akashi.cinema.service.SeatHoldService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/seat-holds")
public class SeatHoldController {

    private final SeatHoldService seatHoldService;

    public SeatHoldController(SeatHoldService seatHoldService) {
        this.seatHoldService = seatHoldService;
    }

    @PostMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<SeatHoldResponse> holdSeats(@Valid @RequestBody SeatHoldRequest request) {
        SeatHoldResponse response = seatHoldService.holdSeats(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/release")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Void> releaseSeats(@Valid @RequestBody SeatHoldReleaseRequest request) {
        seatHoldService.releaseSeats(request);
        return ResponseEntity.noContent().build();
    }
}
