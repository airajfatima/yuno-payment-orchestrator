package com.yuno.payments.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yuno.payments.exception.PaymentNotFoundException;
import com.yuno.payments.model.*;
import com.yuno.payments.model.PaymentDTOs.*;
import com.yuno.payments.service.PaymentOrchestrationService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Controller Layer Tests — PaymentController
 *
 * Classification: Integration (Web Layer)
 * Uses MockMvc to test HTTP request/response without full Spring context.
 * Service is mocked — only controller + validation logic is tested.
 */
@WebMvcTest(PaymentController.class)
@DisplayName("PaymentController Integration Tests")
class PaymentControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @MockBean  private PaymentOrchestrationService orchestrationService;

    private static final String BASE_URL = "/api/v1/payments";

    // ─── POST /api/v1/payments ─────────────────────────────────────────────

    @Test
    @DisplayName("[SANITY] POST /payments with valid request returns 201 Created")
    void createPayment_validRequest_returns201() throws Exception {
        CreatePaymentRequest request = validCardRequest();
        PaymentResponse response = successResponse(request);

        when(orchestrationService.createPayment(any())).thenReturn(response);

        mockMvc.perform(post(BASE_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.paymentMethod").value("CARD"))
                .andExpect(jsonPath("$.currency").value("INR"));
    }

    @Test
    @DisplayName("[REGRESSION] POST /payments with missing idempotencyKey returns 400")
    void createPayment_missingIdempotencyKey_returns400() throws Exception {
        CreatePaymentRequest request = validCardRequest();
        request.setIdempotencyKey(null);

        mockMvc.perform(post(BASE_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
    }

    @Test
    @DisplayName("[REGRESSION] POST /payments with negative amount returns 400")
    void createPayment_negativeAmount_returns400() throws Exception {
        CreatePaymentRequest request = validCardRequest();
        request.setAmount(new BigDecimal("-10.00"));

        mockMvc.perform(post(BASE_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("[REGRESSION] POST /payments with invalid currency code returns 400")
    void createPayment_invalidCurrency_returns400() throws Exception {
        CreatePaymentRequest request = validCardRequest();
        request.setCurrency("US"); // must be 3-letter ISO code

        mockMvc.perform(post(BASE_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("[REGRESSION] POST /payments with zero amount returns 400")
    void createPayment_zeroAmount_returns400() throws Exception {
        CreatePaymentRequest request = validCardRequest();
        request.setAmount(BigDecimal.ZERO);

        mockMvc.perform(post(BASE_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("[REGRESSION] POST /payments with missing merchantId returns 400")
    void createPayment_missingMerchantId_returns400() throws Exception {
        CreatePaymentRequest request = validCardRequest();
        request.setMerchantId("");

        mockMvc.perform(post(BASE_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    // ─── GET /api/v1/payments/{id} ─────────────────────────────────────────

    @Test
    @DisplayName("[SANITY] GET /payments/{id} returns 200 with payment details")
    void getPayment_exists_returns200() throws Exception {
        UUID paymentId = UUID.randomUUID();
        PaymentResponse response = PaymentResponse.builder()
                .id(paymentId)
                .status(PaymentStatus.SUCCESS)
                .paymentMethod(PaymentMethod.CARD)
                .amount(new BigDecimal("100.00"))
                .currency("INR")
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        when(orchestrationService.getPayment(paymentId)).thenReturn(response);

        mockMvc.perform(get(BASE_URL + "/" + paymentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(paymentId.toString()))
                .andExpect(jsonPath("$.status").value("SUCCESS"));
    }

    @Test
    @DisplayName("[REGRESSION] GET /payments/{id} with unknown ID returns 404")
    void getPayment_notFound_returns404() throws Exception {
        UUID unknownId = UUID.randomUUID();
        when(orchestrationService.getPayment(unknownId))
                .thenThrow(new PaymentNotFoundException("Payment not found: " + unknownId));

        mockMvc.perform(get(BASE_URL + "/" + unknownId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("PAYMENT_NOT_FOUND"));
    }

    @Test
    @DisplayName("[REGRESSION] GET /payments with invalid UUID format returns 400")
    void getPayment_invalidUuidFormat_returns400() throws Exception {
        mockMvc.perform(get(BASE_URL + "/not-a-uuid"))
                .andExpect(status().isBadRequest());
    }

    // ─── Helpers ──────────────────────────────────────────────────────────

    private CreatePaymentRequest validCardRequest() {
        return CreatePaymentRequest.builder()
                .idempotencyKey("idem-key-" + UUID.randomUUID())
                .merchantId("merchant-001")
                .amount(new BigDecimal("100.00"))
                .currency("INR")
                .paymentMethod(PaymentMethod.CARD)
                .description("Test CARD payment")
                .build();
    }

    private PaymentResponse successResponse(CreatePaymentRequest request) {
        return PaymentResponse.builder()
                .id(UUID.randomUUID())
                .idempotencyKey(request.getIdempotencyKey())
                .merchantId(request.getMerchantId())
                .amount(request.getAmount())
                .currency(request.getCurrency())
                .paymentMethod(request.getPaymentMethod())
                .status(PaymentStatus.SUCCESS)
                .assignedProvider("PROVIDER_A")
                .providerTransactionId("TXN-TEST-001")
                .attemptCount(1)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
    }
}
