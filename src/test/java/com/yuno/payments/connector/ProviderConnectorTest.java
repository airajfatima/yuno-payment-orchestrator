package com.yuno.payments.connector;

import com.yuno.payments.model.Payment;
import com.yuno.payments.model.PaymentMethod;
import com.yuno.payments.model.PaymentStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

/**
 * Unit Tests — Provider Connectors (A and B)
 *
 * Classification: Sanity + Regression
 * Validates provider simulation logic for success and various failure modes.
 */
@DisplayName("Provider Connector Unit Tests")
class ProviderConnectorTest {

    private ProviderAConnector providerA;
    private ProviderBConnector providerB;

    @BeforeEach
    void setUp() {
        providerA = new ProviderAConnector();
        providerB = new ProviderBConnector();
    }

    // ─── Provider A (CARD) Tests ───────────────────────────────────────────

    @Test
    @DisplayName("[SANITY] Provider A: successful CARD payment")
    void providerA_successfulPayment() {
        Payment payment = buildPayment(new BigDecimal("100.00"), PaymentMethod.CARD);
        PaymentProviderConnector.ProviderResponse response = providerA.charge(payment);

        assertThat(response.isSuccess()).isTrue();
        assertThat(response.getTransactionId()).isNotBlank().startsWith("PROVIDER_A-TXN-");
        assertThat(response.getErrorMessage()).isNull();
    }

    @Test
    @DisplayName("[SANITY] Provider A: hard decline (amount ending .99)")
    void providerA_hardDecline() {
        Payment payment = buildPayment(new BigDecimal("50.99"), PaymentMethod.CARD);
        PaymentProviderConnector.ProviderResponse response = providerA.charge(payment);

        assertThat(response.isSuccess()).isFalse();
        assertThat(response.isRetryable()).isFalse();
        assertThat(response.getErrorMessage()).containsIgnoringCase("declined");
    }

    @Test
    @DisplayName("[REGRESSION] Provider A: transient failure (amount ending .55) is retryable")
    void providerA_transientFailure_isRetryable() {
        Payment payment = buildPayment(new BigDecimal("200.55"), PaymentMethod.CARD);
        PaymentProviderConnector.ProviderResponse response = providerA.charge(payment);

        assertThat(response.isSuccess()).isFalse();
        assertThat(response.isRetryable()).isTrue();
        assertThat(response.getErrorMessage()).containsIgnoringCase("timeout");
    }

    @Test
    @DisplayName("[REGRESSION] Provider A: providerName returns PROVIDER_A")
    void providerA_providerName() {
        assertThat(providerA.providerName()).isEqualTo("PROVIDER_A");
    }

    // ─── Provider B (UPI) Tests ────────────────────────────────────────────

    @Test
    @DisplayName("[SANITY] Provider B: successful UPI payment")
    void providerB_successfulPayment() {
        Payment payment = buildPayment(new BigDecimal("500.00"), PaymentMethod.UPI);
        PaymentProviderConnector.ProviderResponse response = providerB.charge(payment);

        assertThat(response.isSuccess()).isTrue();
        assertThat(response.getTransactionId()).startsWith("PROVIDER_B-TXN-");
    }

    @Test
    @DisplayName("[SANITY] Provider B: insufficient balance (amount = 0.01)")
    void providerB_insufficientBalance() {
        Payment payment = buildPayment(new BigDecimal("0.01"), PaymentMethod.UPI);
        PaymentProviderConnector.ProviderResponse response = providerB.charge(payment);

        assertThat(response.isSuccess()).isFalse();
        assertThat(response.isRetryable()).isFalse();
        assertThat(response.getErrorMessage()).containsIgnoringCase("balance");
    }

    @Test
    @DisplayName("[REGRESSION] Provider B: invalid VPA (amount ending .77) is non-retryable")
    void providerB_invalidVpa_nonRetryable() {
        Payment payment = buildPayment(new BigDecimal("300.77"), PaymentMethod.UPI);
        PaymentProviderConnector.ProviderResponse response = providerB.charge(payment);

        assertThat(response.isSuccess()).isFalse();
        assertThat(response.isRetryable()).isFalse();
        assertThat(response.getErrorMessage()).containsIgnoringCase("VPA");
    }

    @Test
    @DisplayName("[REGRESSION] Provider B: UPI network error (amount ending .33) is retryable")
    void providerB_networkError_retryable() {
        Payment payment = buildPayment(new BigDecimal("100.33"), PaymentMethod.UPI);
        PaymentProviderConnector.ProviderResponse response = providerB.charge(payment);

        assertThat(response.isSuccess()).isFalse();
        assertThat(response.isRetryable()).isTrue();
    }

    @Test
    @DisplayName("[REGRESSION] Provider B: providerName returns PROVIDER_B")
    void providerB_providerName() {
        assertThat(providerB.providerName()).isEqualTo("PROVIDER_B");
    }

    // ─── Helper ───────────────────────────────────────────────────────────

    private Payment buildPayment(BigDecimal amount, PaymentMethod method) {
        return Payment.builder()
                .id(UUID.randomUUID())
                .idempotencyKey("test-key-" + UUID.randomUUID())
                .merchantId("merchant-001")
                .amount(amount)
                .currency("INR")
                .paymentMethod(method)
                .status(PaymentStatus.PROCESSING)
                .build();
    }
}
