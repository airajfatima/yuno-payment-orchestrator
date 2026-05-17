package com.yuno.payments.controller;

import com.yuno.payments.model.PaymentDTOs.*;
import com.yuno.payments.service.PaymentOrchestrationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/**
 * Payment REST Controller
 *
 * Exposes two endpoints:
 *   POST /api/v1/payments        → Create and process a payment
 *   GET  /api/v1/payments/{id}   → Fetch payment status by ID
 *
 * Validation is handled by Bean Validation (@Valid).
 * Error handling is centralized in GlobalExceptionHandler.
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentOrchestrationService orchestrationService;

    /**
     * Create a new payment.
     *
     * Returns HTTP 201 (Created) on first successful creation.
     * Returns HTTP 200 (OK) when an existing payment is returned due to idempotency.
     *
     * The response body is identical in both cases — clients can check the
     * `status` field to determine outcome.
     */
    @PostMapping
    public ResponseEntity<PaymentResponse> createPayment(
            @Valid @RequestBody CreatePaymentRequest request) {

        log.info("POST /api/v1/payments | merchantId={} | idempotencyKey={}",
                request.getMerchantId(), request.getIdempotencyKey());

        PaymentResponse response = orchestrationService.createPayment(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /**
     * Retrieve payment details and current status by payment ID.
     *
     * Returns HTTP 200 with the payment object.
     * Returns HTTP 404 if the payment ID does not exist.
     */
    @GetMapping("/{paymentId}")
    public ResponseEntity<PaymentResponse> getPayment(
            @PathVariable UUID paymentId) {

        log.info("GET /api/v1/payments/{}", paymentId);

        PaymentResponse response = orchestrationService.getPayment(paymentId);
        return ResponseEntity.ok(response);
    }
}
