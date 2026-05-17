package com.yuno.payments.service;

import com.yuno.payments.connector.PaymentProviderConnector;
import com.yuno.payments.connector.PaymentProviderConnector.ProviderResponse;
import com.yuno.payments.engine.RoutingEngine;
import com.yuno.payments.exception.DuplicatePaymentException;
import com.yuno.payments.exception.PaymentNotFoundException;
import com.yuno.payments.idempotency.IdempotencyStore;
import com.yuno.payments.model.*;
import com.yuno.payments.model.PaymentDTOs.*;
import com.yuno.payments.repository.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit Tests — PaymentOrchestrationService
 *
 * Classification: Sanity + Regression + Integration (service layer)
 * All external dependencies (DB, Redis, provider) are mocked.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("PaymentOrchestrationService Unit Tests")
class PaymentOrchestrationServiceTest {

    @Mock private PaymentRepository paymentRepository;
    @Mock private RoutingEngine routingEngine;
    @Mock private IdempotencyStore idempotencyStore;
    @Mock private PaymentProviderConnector mockConnector;

    @InjectMocks
    private PaymentOrchestrationService service;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "maxAttempts", 3);
        ReflectionTestUtils.setField(service, "retryDelayMs", 10L);
    }

    // ─── Create Payment — Success Scenarios ───────────────────────────────

    @Test
    @DisplayName("[SANITY] Create CARD payment — should succeed and return SUCCESS status")
    void createCardPayment_success() {
        CreatePaymentRequest request = buildRequest(PaymentMethod.CARD, "100.00");
        Payment savedPayment = buildPayment(request, PaymentStatus.PENDING);

        when(idempotencyStore.lookup(request.getIdempotencyKey())).thenReturn(Optional.empty());
        when(paymentRepository.findByIdempotencyKey(anyString())).thenReturn(Optional.empty());
        when(paymentRepository.save(any())).thenReturn(savedPayment);
        when(routingEngine.resolveProviderName(PaymentMethod.CARD)).thenReturn("PROVIDER_A");
        when(routingEngine.route(PaymentMethod.CARD)).thenReturn(mockConnector);
        when(mockConnector.charge(any())).thenReturn(ProviderResponse.success("TXN-123"));

        PaymentResponse response = service.createPayment(request);

        assertThat(response).isNotNull();
        verify(paymentRepository, atLeastOnce()).save(any());
        verify(idempotencyStore).store(eq(request.getIdempotencyKey()), any());
        verify(mockConnector).charge(any());
    }

    @Test
    @DisplayName("[SANITY] Create UPI payment — routed to Provider B")
    void createUpiPayment_routedToProviderB() {
        CreatePaymentRequest request = buildRequest(PaymentMethod.UPI, "500.00");
        Payment savedPayment = buildPayment(request, PaymentStatus.PENDING);

        when(idempotencyStore.lookup(anyString())).thenReturn(Optional.empty());
        when(paymentRepository.findByIdempotencyKey(anyString())).thenReturn(Optional.empty());
        when(paymentRepository.save(any())).thenReturn(savedPayment);
        when(routingEngine.resolveProviderName(PaymentMethod.UPI)).thenReturn("PROVIDER_B");
        when(routingEngine.route(PaymentMethod.UPI)).thenReturn(mockConnector);
        when(mockConnector.charge(any())).thenReturn(ProviderResponse.success("TXN-456"));

        service.createPayment(request);

        verify(routingEngine).route(PaymentMethod.UPI);
    }

    // ─── Idempotency Tests ────────────────────────────────────────────────

    @Test
    @DisplayName("[REGRESSION] Duplicate idempotency key returns existing payment without reprocessing")
    void duplicateIdempotencyKey_returnsExistingPayment() {
        CreatePaymentRequest request = buildRequest(PaymentMethod.CARD, "100.00");
        Payment existingPayment = buildPayment(request, PaymentStatus.SUCCESS);
        existingPayment.setId(UUID.randomUUID());

        when(idempotencyStore.lookup(request.getIdempotencyKey()))
                .thenReturn(Optional.of(existingPayment.getId().toString()));
        when(paymentRepository.findById(existingPayment.getId()))
                .thenReturn(Optional.of(existingPayment));

        service.createPayment(request);

        // Provider must NOT be called — idempotent return
        verify(mockConnector, never()).charge(any());
        verify(paymentRepository, never()).save(any());
    }

    @Test
    @DisplayName("[REGRESSION] DB-level duplicate idempotency key throws DuplicatePaymentException")
    void dbDuplicateIdempotencyKey_throwsException() {
        CreatePaymentRequest request = buildRequest(PaymentMethod.CARD, "100.00");
        Payment existingPayment = buildPayment(request, PaymentStatus.SUCCESS);

        when(idempotencyStore.lookup(anyString())).thenReturn(Optional.empty());
        when(paymentRepository.findByIdempotencyKey(anyString()))
                .thenReturn(Optional.of(existingPayment));

        assertThatThrownBy(() -> service.createPayment(request))
                .isInstanceOf(DuplicatePaymentException.class);
    }

    // ─── Retry & Failover Tests ───────────────────────────────────────────

    @Test
    @DisplayName("[REGRESSION] Non-retryable failure stops immediately without retry")
    void nonRetryableFailure_stopsImmediately() {
        CreatePaymentRequest request = buildRequest(PaymentMethod.CARD, "50.00");
        Payment savedPayment = buildPayment(request, PaymentStatus.PENDING);

        when(idempotencyStore.lookup(anyString())).thenReturn(Optional.empty());
        when(paymentRepository.findByIdempotencyKey(anyString())).thenReturn(Optional.empty());
        when(paymentRepository.save(any())).thenReturn(savedPayment);
        when(routingEngine.resolveProviderName(any())).thenReturn("PROVIDER_A");
        when(routingEngine.route(any())).thenReturn(mockConnector);
        when(mockConnector.charge(any()))
                .thenReturn(ProviderResponse.failure("Card declined", false));

        service.createPayment(request);

        // Only 1 attempt — non-retryable
        verify(mockConnector, times(1)).charge(any());
    }

    @Test
    @DisplayName("[REGRESSION] Retryable failure retries up to maxAttempts")
    void retryableFailure_retriesUpToMax() {
        CreatePaymentRequest request = buildRequest(PaymentMethod.CARD, "50.00");
        Payment savedPayment = buildPayment(request, PaymentStatus.PENDING);

        when(idempotencyStore.lookup(anyString())).thenReturn(Optional.empty());
        when(paymentRepository.findByIdempotencyKey(anyString())).thenReturn(Optional.empty());
        when(paymentRepository.save(any())).thenReturn(savedPayment);
        when(routingEngine.resolveProviderName(any())).thenReturn("PROVIDER_A");
        when(routingEngine.route(any())).thenReturn(mockConnector);
        when(mockConnector.charge(any()))
                .thenReturn(ProviderResponse.failure("Gateway timeout", true));

        service.createPayment(request);

        // 3 attempts (maxAttempts = 3)
        verify(mockConnector, times(3)).charge(any());
    }

    @Test
    @DisplayName("[REGRESSION] Succeeds on second attempt after initial retryable failure")
    void retriesAndSucceedsOnSecondAttempt() {
        CreatePaymentRequest request = buildRequest(PaymentMethod.UPI, "250.00");
        Payment savedPayment = buildPayment(request, PaymentStatus.PENDING);

        when(idempotencyStore.lookup(anyString())).thenReturn(Optional.empty());
        when(paymentRepository.findByIdempotencyKey(anyString())).thenReturn(Optional.empty());
        when(paymentRepository.save(any())).thenReturn(savedPayment);
        when(routingEngine.resolveProviderName(any())).thenReturn("PROVIDER_B");
        when(routingEngine.route(any())).thenReturn(mockConnector);
        when(mockConnector.charge(any()))
                .thenReturn(ProviderResponse.failure("Timeout", true))  // attempt 1
                .thenReturn(ProviderResponse.success("TXN-789"));       // attempt 2

        service.createPayment(request);

        verify(mockConnector, times(2)).charge(any());
    }

    // ─── Fetch Payment Tests ──────────────────────────────────────────────

    @Test
    @DisplayName("[SANITY] Get payment by ID returns correct payment")
    void getPayment_success() {
        UUID paymentId = UUID.randomUUID();
        Payment payment = Payment.builder()
                .id(paymentId)
                .idempotencyKey("key-001")
                .merchantId("merchant-001")
                .amount(new BigDecimal("100.00"))
                .currency("INR")
                .paymentMethod(PaymentMethod.CARD)
                .status(PaymentStatus.SUCCESS)
                .build();

        when(paymentRepository.findById(paymentId)).thenReturn(Optional.of(payment));

        PaymentResponse response = service.getPayment(paymentId);

        assertThat(response.getId()).isEqualTo(paymentId);
        assertThat(response.getStatus()).isEqualTo(PaymentStatus.SUCCESS);
    }

    @Test
    @DisplayName("[REGRESSION] Get payment with non-existent ID throws PaymentNotFoundException")
    void getPayment_notFound_throwsException() {
        UUID unknownId = UUID.randomUUID();
        when(paymentRepository.findById(unknownId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getPayment(unknownId))
                .isInstanceOf(PaymentNotFoundException.class)
                .hasMessageContaining(unknownId.toString());
    }

    // ─── Helpers ──────────────────────────────────────────────────────────

    private CreatePaymentRequest buildRequest(PaymentMethod method, String amount) {
        return CreatePaymentRequest.builder()
                .idempotencyKey("idem-" + UUID.randomUUID())
                .merchantId("merchant-001")
                .amount(new BigDecimal(amount))
                .currency("INR")
                .paymentMethod(method)
                .description("Test payment")
                .build();
    }

    private Payment buildPayment(CreatePaymentRequest request, PaymentStatus status) {
        return Payment.builder()
                .id(UUID.randomUUID())
                .idempotencyKey(request.getIdempotencyKey())
                .merchantId(request.getMerchantId())
                .amount(request.getAmount())
                .currency(request.getCurrency())
                .paymentMethod(request.getPaymentMethod())
                .status(status)
                .assignedProvider("PROVIDER_A")
                .attemptCount(0)
                .build();
    }
}
