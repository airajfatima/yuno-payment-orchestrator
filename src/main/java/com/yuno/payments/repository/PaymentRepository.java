package com.yuno.payments.repository;

import com.yuno.payments.model.Payment;
import com.yuno.payments.model.PaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence layer for Payment entities.
 * Spring Data JPA auto-generates implementations at runtime.
 */
@Repository
public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    /**
     * Look up a payment by its idempotency key.
     * Used before processing to detect and return duplicate requests.
     */
    Optional<Payment> findByIdempotencyKey(String idempotencyKey);

    /**
     * Retrieve all payments for a specific merchant (for auditing / reconciliation).
     */
    List<Payment> findByMerchantId(String merchantId);

    /**
     * Find payments in a given status — useful for monitoring dashboards
     * and background retry jobs.
     */
    List<Payment> findByStatus(PaymentStatus status);

    /**
     * Count how many payments a merchant has in a given status.
     * Useful for rate-limiting and fraud checks.
     */
    @Query("SELECT COUNT(p) FROM Payment p WHERE p.merchantId = :merchantId AND p.status = :status")
    long countByMerchantIdAndStatus(String merchantId, PaymentStatus status);
}
