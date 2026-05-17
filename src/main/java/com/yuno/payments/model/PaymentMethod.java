package com.yuno.payments.model;

/**
 * Supported payment methods.
 * The routing engine uses this to determine which provider to call.
 *
 * Routing rules:
 *   CARD  → Provider A
 *   UPI   → Provider B
 */
public enum PaymentMethod {
    CARD,
    UPI
}
