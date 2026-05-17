package com.yuno.payments.model;

/**
 * Full payment lifecycle status.
 *
 * State machine:
 *   PENDING → PROCESSING → SUCCESS
 *                        → FAILED → (retry) → PROCESSING
 *                                 → FAILED_PERMANENTLY
 */
public enum PaymentStatus {
    /** Payment created, not yet sent to any provider */
    PENDING,

    /** Payment dispatched to provider, awaiting response */
    PROCESSING,

    /** Provider confirmed successful charge */
    SUCCESS,

    /** Provider returned a failure; retries may still occur */
    FAILED,

    /** All retry attempts exhausted; payment cannot be recovered */
    FAILED_PERMANENTLY
}
