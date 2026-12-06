package com.akashi.cinema.controller;

import com.akashi.cinema.dto.request.BookingPreviewRequest;
import com.akashi.cinema.dto.response.BookingPreviewResponse;
import com.akashi.cinema.dto.response.BookingResponse;
import com.akashi.cinema.security.CustomUserDetails;
import com.akashi.cinema.service.BookingService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private final BookingService bookingService;

    public BookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @PostMapping("/preview")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<BookingPreviewResponse> previewBooking(@Valid @RequestBody BookingPreviewRequest request) {
        BookingPreviewResponse response = bookingService.previewBooking(request);
        return ResponseEntity.ok(response);
    }

    @PostMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<BookingResponse> createBooking(
            @Valid @RequestBody BookingPreviewRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails
    ) {
        BookingResponse response = bookingService.createBooking(
                request,
                userDetails.getUserId(),
                userDetails.getRole()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<BookingResponse> getBookingById(
            @PathVariable("id") Integer id,
            @AuthenticationPrincipal CustomUserDetails userDetails
    ) {
        BookingResponse response = bookingService.getBookingById(
                id,
                userDetails.getUserId(),
                userDetails.getRole()
        );
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Void> cancelPendingBooking(
            @PathVariable("id") Integer id,
            @RequestParam(name = "keepSeatHolds", defaultValue = "false") boolean keepSeatHolds,
            @AuthenticationPrincipal CustomUserDetails userDetails
    ) {
        bookingService.cancelPendingBooking(
                id,
                keepSeatHolds,
                userDetails.getUserId(),
                userDetails.getRole()
        );
        return ResponseEntity.noContent().build();
    }
}
