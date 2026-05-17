package com.yuno.payments.service;

import com.yuno.payments.connector.PaymentProviderConnector;
import com.yuno.payments.engine.RoutingEngine;
import com.yuno.payments.exception.DuplicatePaymentException;
import com.yuno.payments.exception.PaymentNotFoundException;
import com.yuno.payments.idempotency.IdempotencyStore;
import com.yuno.payments.model.*;
import com.yuno.payments.model.PaymentDTOs.*;
import com.yuno.payments.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Payment Orchestration Service
 *
 * Coordinates the full payment lifecycle:
 * 1. Idempotency check (Redis) — return existing result for duplicate keys
 * 2. Persist payment record (PENDING)
 * 3. Route to correct provider via RoutingEngine
 * 4. Execute charge with retry & failover logic
 * 5. Update persisted status (SUCCESS / FAILED_PERMANENTLY)
 * 6. Return response DTO
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentOrchestrationService {

    private final PaymentRepository paymentRepository;
    private final RoutingEngine routingEngine;
    private final IdempotencyStore idempotencyStore;

    /** Maximum number of attempts before giving up (configurable via application.yml) */
    @Value("${payment.retry.max-attempts:3}")
    private int maxAttempts;

    /** Delay in ms between retries */
    @Value("${payment.retry.delay-ms:500}")
    private long retryDelayMs;

    // ─── Create Payment ────────────────────────────────────────────────────

    /**
     * Creates and processes a new payment.
     *
     * Idempotency: if the same idempotency key has been used before,
     * the existing payment record is returned without re-processing.
     */
    @Transactional
    public PaymentResponse createPayment(CreatePaymentRequest request) {
        log.info("CreatePayment request: merchantId={}, method={}, amount={} {}",
                request.getMerchantId(), request.getPaymentMethod(),
                request.getAmount(), request.getCurrency());

        // 1. Check idempotency store first (fast Redis lookup)
        var existing = idempotencyStore.lookup(request.getIdempotencyKey());
        if (existing.isPresent()) {
            log.info("Duplicate request detected for idempotencyKey={}, returning existing paymentId={}",
                    request.getIdempotencyKey(), existing.get());
            Payment existingPayment = paymentRepository.findById(UUID.fromString(existing.get()))
                    .orElseThrow(() -> new IllegalStateException(
                            "Idempotency store pointed to a non-existent payment: " + existing.get()));
            return toResponse(existingPayment);
        }

        // 2. Guard against race conditions: check DB as well
        paymentRepository.findByIdempotencyKey(request.getIdempotencyKey())
                .ifPresent(p -> {
                    throw new DuplicatePaymentException(
                            "Payment with idempotency key already exists: " + request.getIdempotencyKey());
                });

        // 3. Persist initial record in PENDING state
        Payment payment = Payment.builder()
                .idempotencyKey(request.getIdempotencyKey())
                .merchantId(request.getMerchantId())
                .amount(request.getAmount())
                .currency(request.getCurrency())
                .paymentMethod(request.getPaymentMethod())
                .status(PaymentStatus.PENDING)
                .description(request.getDescription())
                .assignedProvider(routingEngine.resolveProviderName(request.getPaymentMethod()))
                .build();

        payment = paymentRepository.save(payment);
        log.info("Payment created with id={}, assigned to provider={}", payment.getId(), payment.getAssignedProvider());

        // 4. Register in idempotency store (before processing to handle crashes)
        idempotencyStore.store(request.getIdempotencyKey(), payment.getId().toString());

        // 5. Execute payment with retry logic
        payment = executeWithRetry(payment);

        // 6. Persist final state
        payment = paymentRepository.save(payment);
        log.info("Payment id={} finalized with status={}", payment.getId(), payment.getStatus());

        return toResponse(payment);
    }

    // ─── Fetch Payment ─────────────────────────────────────────────────────

    /**
     * Retrieves a payment by its ID.
     *
     * @throws PaymentNotFoundException if no payment exists with the given ID
     */
    @Transactional(readOnly = true)
    public PaymentResponse getPayment(UUID paymentId) {
        log.info("Fetching payment id={}", paymentId);
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new PaymentNotFoundException("Payment not found: " + paymentId));
        return toResponse(payment);
    }

    // ─── Retry & Failover Logic ────────────────────────────────────────────

    /**
     * Executes the payment charge against the assigned provider with retry logic.
     *
     * Retry policy:
     * - Retries up to `maxAttempts` times total
     * - Only retries on retryable errors (e.g. network timeouts)
     * - Non-retryable errors (e.g. card declined) fail immediately
     * - Exponential backoff between attempts
     */
    private Payment executeWithRetry(Payment payment) {
        PaymentProviderConnector connector = routingEngine.route(payment.getPaymentMethod());

        PaymentProviderConnector.ProviderResponse response = null;

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            log.info("Payment id={} attempt {}/{} via {}",
                    payment.getId(), attempt, maxAttempts, connector.providerName());

            payment.setStatus(PaymentStatus.PROCESSING);
            payment.setAttemptCount(attempt);
            paymentRepository.save(payment); // persist intermediate state

            response = connector.charge(payment);

            if (response.isSuccess()) {
                payment.setStatus(PaymentStatus.SUCCESS);
                payment.setProviderTransactionId(response.getTransactionId());
                payment.setFailureReason(null);
                log.info("Payment id={} succeeded on attempt {} with txnId={}",
                        payment.getId(), attempt, response.getTransactionId());
                return payment;
            }

            // Failed — check if we should retry
            payment.setStatus(PaymentStatus.FAILED);
            payment.setFailureReason(response.getErrorMessage());
            log.warn("Payment id={} attempt {} failed: retryable={}, reason={}",
                    payment.getId(), attempt, response.isRetryable(), response.getErrorMessage());

            if (!response.isRetryable()) {
                log.warn("Non-retryable failure for payment id={}, stopping immediately.", payment.getId());
                break;
            }

            // Wait before retrying (exponential backoff)
            if (attempt < maxAttempts) {
                waitBeforeRetry(attempt);
            }
        }

        // All attempts exhausted
        payment.setStatus(PaymentStatus.FAILED_PERMANENTLY);
        log.error("Payment id={} permanently failed after {} attempts. Last error: {}",
                payment.getId(), payment.getAttemptCount(),
                response != null ? response.getErrorMessage() : "unknown");

        return payment;
    }

    /**
     * Exponential backoff: waits retryDelayMs * 2^(attempt-1)
     * e.g. attempt 1→0ms, attempt 2→500ms, attempt 3→1000ms
     */
    private void waitBeforeRetry(int attempt) {
        long waitMs = retryDelayMs * (long) Math.pow(2, attempt - 1);
        log.debug("Waiting {}ms before retry attempt {}", waitMs, attempt + 1);
        try {
            Thread.sleep(waitMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // ─── Mapper ────────────────────────────────────────────────────────────

    private PaymentResponse toResponse(Payment payment) {
        return PaymentResponse.builder()
                .id(payment.getId())
                .idempotencyKey(payment.getIdempotencyKey())
                .merchantId(payment.getMerchantId())
                .amount(payment.getAmount())
                .currency(payment.getCurrency())
                .paymentMethod(payment.getPaymentMethod())
                .status(payment.getStatus())
                .assignedProvider(payment.getAssignedProvider())
                .providerTransactionId(payment.getProviderTransactionId())
                .attemptCount(payment.getAttemptCount())
                .failureReason(payment.getFailureReason())
                .description(payment.getDescription())
                .createdAt(payment.getCreatedAt())
                .updatedAt(payment.getUpdatedAt())
                .build();
    }
}
