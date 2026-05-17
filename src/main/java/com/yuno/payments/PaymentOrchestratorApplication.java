package com.yuno.payments;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Yuno Payment Orchestrator - Main Application Entry Point
 *
 * This application implements a simplified payment orchestration system that:
 * - Routes payments to different providers based on payment method (CARD → Provider A, UPI → Provider B)
 * - Supports idempotency via Redis/DB store to prevent duplicate processing
 * - Implements retry & failover logic for resilient payment processing
 * - Tracks payment status through its full lifecycle
 */
@SpringBootApplication
public class PaymentOrchestratorApplication {

    public static void main(String[] args) {
        SpringApplication.run(PaymentOrchestratorApplication.class, args);
    }
}
