package com.yuno.payments.exception;

/**
 * Thrown when a payment is not found by ID.
 * Maps to HTTP 404 in GlobalExceptionHandler.
 */
public class PaymentNotFoundException extends RuntimeException {
    public PaymentNotFoundException(String message) {
        super(message);
    }
}
