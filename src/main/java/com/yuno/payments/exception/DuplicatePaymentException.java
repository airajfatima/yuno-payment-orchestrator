package com.yuno.payments.exception;

/**
 * Thrown when a duplicate idempotency key is detected at the DB level
 * (race condition guard beyond the Redis check).
 * Maps to HTTP 409 Conflict in GlobalExceptionHandler.
 */
public class DuplicatePaymentException extends RuntimeException {
    public DuplicatePaymentException(String message) {
        super(message);
    }
}
