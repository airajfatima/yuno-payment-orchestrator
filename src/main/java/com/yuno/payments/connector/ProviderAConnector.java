package com.yuno.payments.connector;

import com.yuno.payments.model.Payment;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Provider A Connector — handles CARD payments.
 *
 * In production this would make an HTTP call to the real provider's API.
 * Here we simulate responses based on amount thresholds to allow
 * deterministic testing without a live provider.
 *
 * Simulation rules (based on amount):
 *   amount ending in .99  → non-retryable failure (e.g. card declined)
 *   amount ending in .55  → retryable failure (e.g. timeout)
 *   everything else       → success
 */
@Slf4j
@Component
public class ProviderAConnector implements PaymentProviderConnector {

    private static final String PROVIDER_NAME = "PROVIDER_A";

    @Override
    public String providerName() {
        return PROVIDER_NAME;
    }

    @Override
    public ProviderResponse charge(Payment payment) {
        log.info("[{}] Processing CARD payment id={} amount={} {}",
                PROVIDER_NAME, payment.getId(), payment.getAmount(), payment.getCurrency());

        // Simulate network latency
        simulateLatency();

        String amountStr = payment.getAmount().toPlainString();

        // Simulate hard decline
        if (amountStr.endsWith(".99")) {
            log.warn("[{}] Hard decline for payment id={}", PROVIDER_NAME, payment.getId());
            return ProviderResponse.failure("Card declined by issuing bank", false);
        }

        // Simulate transient failure (retryable)
        if (amountStr.endsWith(".55")) {
            log.warn("[{}] Transient failure for payment id={}", PROVIDER_NAME, payment.getId());
            return ProviderResponse.failure("Provider gateway timeout", true);
        }

        String txnId = PROVIDER_NAME + "-TXN-" + UUID.randomUUID().toString().toUpperCase().replace("-", "").substring(0, 16);
        log.info("[{}] Payment succeeded. transactionId={}", PROVIDER_NAME, txnId);
        return ProviderResponse.success(txnId);
    }

    private void simulateLatency() {
        try {
            Thread.sleep(50); // 50ms simulated network call
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
