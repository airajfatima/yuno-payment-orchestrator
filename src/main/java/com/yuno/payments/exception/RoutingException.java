package com.yuno.payments.exception;

/**
 * Thrown when the RoutingEngine cannot find a provider for a given payment method.
 * Maps to HTTP 422 Unprocessable Entity in GlobalExceptionHandler.
 */
public class RoutingException extends RuntimeException {
    public RoutingException(String message) {
        super(message);
    }
}
