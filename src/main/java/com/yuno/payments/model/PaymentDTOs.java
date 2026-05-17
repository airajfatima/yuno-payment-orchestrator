package com.yuno.payments.model;

import jakarta.validation.constraints.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * DTO classes for Payment API request/response.
 * Using inner static classes to keep related DTOs co-located.
 */
public class PaymentDTOs {

    // ─── Request ─────────────────────────────────────────────────────────────

    /**
     * Payload for POST /api/v1/payments
     */
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class CreatePaymentRequest {

        /**
         * Idempotency key supplied by the merchant to prevent duplicate charges.
         * Must be unique per merchant per logical payment attempt.
         */
        @NotBlank(message = "Idempotency key must not be blank")
        @Size(min = 8, max = 128, message = "Idempotency key must be between 8 and 128 characters")
        private String idempotencyKey;

        @NotBlank(message = "Merchant ID must not be blank")
        @Size(max = 64, message = "Merchant ID must not exceed 64 characters")
        private String merchantId;

        @NotNull(message = "Amount is required")
        @DecimalMin(value = "0.01", message = "Amount must be greater than zero")
        @Digits(integer = 17, fraction = 2, message = "Amount must have at most 2 decimal places")
        private BigDecimal amount;

        @NotBlank(message = "Currency is required")
        @Pattern(regexp = "^[A-Z]{3}$", message = "Currency must be a valid ISO 4217 code (e.g. INR, USD)")
        private String currency;

        @NotNull(message = "Payment method is required")
        private PaymentMethod paymentMethod;

        @Size(max = 256, message = "Description must not exceed 256 characters")
        private String description;
    }

    // ─── Response ────────────────────────────────────────────────────────────

    /**
     * Response for both POST /api/v1/payments and GET /api/v1/payments/{id}
     */
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class PaymentResponse {

        private UUID id;
        private String idempotencyKey;
        private String merchantId;
        private BigDecimal amount;
        private String currency;
        private PaymentMethod paymentMethod;
        private PaymentStatus status;
        private String assignedProvider;
        private String providerTransactionId;
        private int attemptCount;
        private String failureReason;
        private String description;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
    }

    // ─── Error ───────────────────────────────────────────────────────────────

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ErrorResponse {
        private String errorCode;
        private String message;
        private LocalDateTime timestamp;
    }
}
