package com.akashi.cinema.controller;

import com.akashi.cinema.dto.request.CreateBankTransferRequest;
import com.akashi.cinema.dto.response.BankTransferResponse;
import com.akashi.cinema.security.CustomUserDetails;
import com.akashi.cinema.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/bank-transfer")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<BankTransferResponse> createBankTransfer(
            @Valid @RequestBody CreateBankTransferRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails
    ) {
        BankTransferResponse response = paymentService.createBankTransfer(
                request.getBookingId(),
                userDetails.getUserId(),
                userDetails.getRole()
        );
        return ResponseEntity.ok(response);
    }

    @PostMapping("/sepay/webhook")
    public ResponseEntity<Map<String, Object>> handleSepayWebhook(
            @RequestHeader(value = "Authorization", required = false) String authorizationHeader,
            @RequestBody String rawPayload
    ) {
        paymentService.handleSepayWebhook(authorizationHeader, rawPayload);
        return ResponseEntity.ok(Map.of("success", true));
    }

    @PostMapping("/confirm-manual")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<Map<String, Object>> confirmManualPayment(
            @Valid @RequestBody CreateBankTransferRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails
    ) {
        paymentService.confirmManualPayment(request.getBookingId(), userDetails.getUserId());
        return ResponseEntity.ok(Map.of("success", true, "bookingStatus", "PAID"));
    }
}
