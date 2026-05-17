package com.yuno.payments.connector;

import com.yuno.payments.model.Payment;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Provider B Connector — handles UPI payments.
 *
 * Simulation rules (based on amount):
 *   amount == 0.01        → insufficient balance (non-retryable)
 *   amount ending in .77  → VPA not found (non-retryable)
 *   amount ending in .33  → UPI network error (retryable)
 *   everything else       → success
 */
@Slf4j
@Component
public class ProviderBConnector implements PaymentProviderConnector {

    private static final String PROVIDER_NAME = "PROVIDER_B";

    @Override
    public String providerName() {
        return PROVIDER_NAME;
    }

    @Override
    public ProviderResponse charge(Payment payment) {
        log.info("[{}] Processing UPI payment id={} amount={} {}",
                PROVIDER_NAME, payment.getId(), payment.getAmount(), payment.getCurrency());

        simulateLatency();

        String amountStr = payment.getAmount().toPlainString();

        if ("0.01".equals(amountStr)) {
            log.warn("[{}] Insufficient balance for payment id={}", PROVIDER_NAME, payment.getId());
            return ProviderResponse.failure("Insufficient balance in UPI account", false);
        }

        if (amountStr.endsWith(".77")) {
            log.warn("[{}] VPA not found for payment id={}", PROVIDER_NAME, payment.getId());
            return ProviderResponse.failure("VPA (UPI ID) not found or invalid", false);
        }

        if (amountStr.endsWith(".33")) {
            log.warn("[{}] UPI network error for payment id={}", PROVIDER_NAME, payment.getId());
            return ProviderResponse.failure("UPI network temporarily unavailable", true);
        }

        String txnId = PROVIDER_NAME + "-TXN-" + UUID.randomUUID().toString().toUpperCase().replace("-", "").substring(0, 16);
        log.info("[{}] UPI payment succeeded. transactionId={}", PROVIDER_NAME, txnId);
        return ProviderResponse.success(txnId);
    }

    private void simulateLatency() {
        try {
            Thread.sleep(40);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
