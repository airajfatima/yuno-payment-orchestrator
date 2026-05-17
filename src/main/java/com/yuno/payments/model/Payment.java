package com.yuno.payments.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Core Payment entity persisted to the database.
 * Tracks a payment from creation through final resolution.
 */
@Entity
@Table(name = "payments", indexes = {
    @Index(name = "idx_payments_idempotency_key", columnList = "idempotencyKey", unique = true),
    @Index(name = "idx_payments_status", columnList = "status"),
    @Index(name = "idx_payments_merchant_id", columnList = "merchantId")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** Merchant-supplied idempotency key to prevent duplicate payments */
    @Column(nullable = false, unique = true, length = 128)
    private String idempotencyKey;

    /** Merchant identifier */
    @Column(nullable = false, length = 64)
    private String merchantId;

    /** Payment amount in smallest currency unit (e.g. paise for INR) */
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    /** ISO 4217 currency code */
    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private PaymentMethod paymentMethod;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private PaymentStatus status;

    /** Which provider handled this payment (PROVIDER_A or PROVIDER_B) */
    @Column(length = 32)
    private String assignedProvider;

    /** Provider's own transaction reference */
    @Column(length = 128)
    private String providerTransactionId;

    /** Number of attempts made (for retry tracking) */
    @Column(nullable = false)
    @Builder.Default
    private int attemptCount = 0;

    /** Human-readable reason for failures */
    @Column(length = 512)
    private String failureReason;

    /** Optional cardholder / payer description */
    @Column(length = 256)
    private String description;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private LocalDateTime updatedAt;
}
