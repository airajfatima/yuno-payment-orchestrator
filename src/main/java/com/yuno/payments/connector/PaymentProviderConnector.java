package com.yuno.payments.connector;

import com.yuno.payments.model.Payment;
import lombok.*;

/**
 * Common interface that every payment provider connector must implement.
 *
 * Adding a new provider = implement this interface + register in RoutingEngine.
 * No changes required anywhere else (Open/Closed Principle).
 */
public interface PaymentProviderConnector {

    /**
     * Returns the unique name of this provider (e.g. "PROVIDER_A").
     */
    String providerName();

    /**
     * Attempt to charge the customer via this provider.
     *
     * @param payment the payment entity containing all charge details
     * @return a ProviderResponse indicating success or failure
     */
    ProviderResponse charge(Payment payment);

    // ─── Response Model ───────────────────────────────────────────────────

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    class ProviderResponse {

        /** Whether the provider accepted and processed the payment */
        private boolean success;

        /** Provider's own reference ID for the transaction */
        private String transactionId;

        /** Human-readable failure message (only populated on failure) */
        private String errorMessage;

        /**
         * Whether the error is retryable.
         * Examples of NON-retryable: insufficient funds, card blocked.
         * Examples of retryable: network timeout, provider 503.
         */
        private boolean retryable;

        public static ProviderResponse success(String transactionId) {
            return ProviderResponse.builder()
                    .success(true)
                    .transactionId(transactionId)
                    .retryable(false)
                    .build();
        }

        public static ProviderResponse failure(String errorMessage, boolean retryable) {
            return ProviderResponse.builder()
                    .success(false)
                    .errorMessage(errorMessage)
                    .retryable(retryable)
                    .build();
        }
    }
}
