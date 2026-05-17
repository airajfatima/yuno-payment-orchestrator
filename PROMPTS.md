# Test Case Documentation — Yuno Payment Orchestrator

## Overview

This document covers all test cases for the Payment Orchestration System,
including functional requirements, non-functional requirements, classification,
and edge cases.

---

## Functional Requirements

| ID | Requirement | Covered By |
|----|-------------|------------|
| FR-01 | Create a payment via POST API | `PaymentControllerTest`, `PaymentOrchestrationServiceTest` |
| FR-02 | Fetch a payment by ID via GET API | `PaymentControllerTest`, `PaymentOrchestrationServiceTest` |
| FR-03 | Route CARD payments to Provider A | `RoutingEngineTest`, `ProviderConnectorTest` |
| FR-04 | Route UPI payments to Provider B | `RoutingEngineTest`, `ProviderConnectorTest` |
| FR-05 | Retry on transient (retryable) failures | `PaymentOrchestrationServiceTest` |
| FR-06 | Stop immediately on non-retryable failures | `PaymentOrchestrationServiceTest` |
| FR-07 | Idempotency: same key returns existing payment | `PaymentOrchestrationServiceTest` |
| FR-08 | Track payment status through full lifecycle | `PaymentOrchestrationServiceTest` |
| FR-09 | Persist payments in PostgreSQL | `PaymentRepository` (Spring Data) |
| FR-10 | Store idempotency keys in Redis with 24h TTL | `IdempotencyStore` |

---

## Non-Functional Requirements

| ID | Requirement | Implementation |
|----|-------------|----------------|
| NFR-01 | Response time < 2s for successful payments | Simulated latency ~50-90ms per attempt |
| NFR-02 | Input validation on all API fields | Bean Validation (`@Valid`) |
| NFR-03 | No stack traces in error responses | `server.error.include-stacktrace: never` |
| NFR-04 | OWASP: no SQL injection risk | JPA parameterized queries |
| NFR-05 | Retry with exponential backoff | `waitBeforeRetry()` in service |
| NFR-06 | Non-root Docker container | `Dockerfile` — adduser/addgroup |
| NFR-07 | Secrets via environment variables | `application.yml` with `${ENV_VAR:default}` |
| NFR-08 | Health and metrics endpoints | Spring Boot Actuator |

---

## Test Case Matrix

### Classification Key
- **Sanity** — Core happy-path tests; if these fail, nothing else matters
- **Regression** — Guard against known edge cases and previously fixed bugs
- **Integration** — Test multiple layers working together (Controller → Service)

---

### TC-001: Create CARD Payment — Success
- **Class:** Sanity
- **Layer:** Service Unit Test
- **Input:** Valid CARD payment request, amount = 100.00
- **Expected:** `status = SUCCESS`, provider = PROVIDER_A, transactionId populated
- **File:** `PaymentOrchestrationServiceTest#createCardPayment_success`

---

### TC-002: Create UPI Payment — Routed to Provider B
- **Class:** Sanity
- **Layer:** Service Unit Test
- **Input:** Valid UPI payment request
- **Expected:** `RoutingEngine.route(UPI)` called, `PROVIDER_B` connector used
- **File:** `PaymentOrchestrationServiceTest#createUpiPayment_routedToProviderB`

---

### TC-003: POST /payments — HTTP 201 Returned
- **Class:** Sanity
- **Layer:** Controller Integration Test
- **Input:** Valid JSON request body
- **Expected:** HTTP 201, response body contains `status`, `paymentMethod`, `currency`
- **File:** `PaymentControllerTest#createPayment_validRequest_returns201`

---

### TC-004: GET /payments/{id} — Existing Payment
- **Class:** Sanity
- **Layer:** Controller Integration Test
- **Input:** Valid payment UUID
- **Expected:** HTTP 200, payment details returned
- **File:** `PaymentControllerTest#getPayment_exists_returns200`

---

### TC-005: Provider A Successful Charge
- **Class:** Sanity
- **Layer:** Connector Unit Test
- **Input:** Payment with amount 100.00 (CARD)
- **Expected:** `success = true`, `transactionId` starts with `PROVIDER_A-TXN-`
- **File:** `ProviderConnectorTest#providerA_successfulPayment`

---

### TC-006: Provider B Successful Charge
- **Class:** Sanity
- **Layer:** Connector Unit Test
- **Input:** Payment with amount 500.00 (UPI)
- **Expected:** `success = true`, `transactionId` starts with `PROVIDER_B-TXN-`
- **File:** `ProviderConnectorTest#providerB_successfulPayment`

---

### TC-007: CARD Routes to Provider A
- **Class:** Sanity
- **Layer:** Engine Unit Test
- **Input:** `PaymentMethod.CARD`
- **Expected:** Returns `ProviderAConnector` (name = `PROVIDER_A`)
- **File:** `RoutingEngineTest#cardShouldRouteToProviderA`

---

### TC-008: UPI Routes to Provider B
- **Class:** Sanity
- **Layer:** Engine Unit Test
- **Input:** `PaymentMethod.UPI`
- **Expected:** Returns `ProviderBConnector` (name = `PROVIDER_B`)
- **File:** `RoutingEngineTest#upiShouldRouteToProviderB`

---

### TC-009: Idempotency — Duplicate Key Returns Existing Payment
- **Class:** Regression
- **Layer:** Service Unit Test
- **Input:** Same `idempotencyKey` sent twice
- **Expected:** Provider called only once; second call returns existing payment
- **File:** `PaymentOrchestrationServiceTest#duplicateIdempotencyKey_returnsExistingPayment`

---

### TC-010: DB-Level Duplicate Idempotency Key
- **Class:** Regression
- **Layer:** Service Unit Test
- **Input:** Key not in Redis but found in DB (race condition)
- **Expected:** `DuplicatePaymentException` thrown
- **File:** `PaymentOrchestrationServiceTest#dbDuplicateIdempotencyKey_throwsException`

---

### TC-011: Non-Retryable Failure — No Retry
- **Class:** Regression
- **Layer:** Service Unit Test
- **Input:** Provider returns `retryable = false`
- **Expected:** Provider called exactly **1** time, status = `FAILED_PERMANENTLY`
- **File:** `PaymentOrchestrationServiceTest#nonRetryableFailure_stopsImmediately`

---

### TC-012: Retryable Failure — Retries Up to Max
- **Class:** Regression
- **Layer:** Service Unit Test
- **Input:** Provider always returns `retryable = true`
- **Expected:** Provider called exactly **3** times (maxAttempts)
- **File:** `PaymentOrchestrationServiceTest#retryableFailure_retriesUpToMax`

---

### TC-013: Retryable Failure Then Success on Second Attempt
- **Class:** Regression
- **Layer:** Service Unit Test
- **Input:** Provider fails on attempt 1 (retryable), succeeds on attempt 2
- **Expected:** Provider called 2 times, final status = `SUCCESS`
- **File:** `PaymentOrchestrationServiceTest#retriesAndSucceedsOnSecondAttempt`

---

### TC-014: GET with Non-Existent ID Returns 404
- **Class:** Regression
- **Layer:** Controller Integration Test
- **Input:** Unknown UUID
- **Expected:** HTTP 404, `errorCode = PAYMENT_NOT_FOUND`
- **File:** `PaymentControllerTest#getPayment_notFound_returns404`

---

### TC-015: GET with Invalid UUID Format Returns 400
- **Class:** Regression
- **Layer:** Controller Integration Test
- **Input:** Path `/api/v1/payments/not-a-uuid`
- **Expected:** HTTP 400
- **File:** `PaymentControllerTest#getPayment_invalidUuidFormat_returns400`

---

### TC-016: POST — Missing idempotencyKey Returns 400
- **Class:** Regression
- **Layer:** Controller Integration Test
- **Input:** Request body without `idempotencyKey`
- **Expected:** HTTP 400, `errorCode = VALIDATION_ERROR`
- **File:** `PaymentControllerTest#createPayment_missingIdempotencyKey_returns400`

---

### TC-017: POST — Negative Amount Returns 400
- **Class:** Regression
- **Layer:** Controller Integration Test
- **Input:** `amount = -10.00`
- **Expected:** HTTP 400
- **File:** `PaymentControllerTest#createPayment_negativeAmount_returns400`

---

### TC-018: POST — Zero Amount Returns 400
- **Class:** Regression
- **Layer:** Controller Integration Test
- **Input:** `amount = 0.00`
- **Expected:** HTTP 400
- **File:** `PaymentControllerTest#createPayment_zeroAmount_returns400`

---

### TC-019: POST — Invalid Currency Code Returns 400
- **Class:** Regression
- **Layer:** Controller Integration Test
- **Input:** `currency = "US"` (not 3 letters)
- **Expected:** HTTP 400
- **File:** `PaymentControllerTest#createPayment_invalidCurrency_returns400`

---

### TC-020: Provider A — Hard Decline (Non-Retryable)
- **Class:** Regression
- **Layer:** Connector Unit Test
- **Input:** `amount = 50.99`
- **Expected:** `success = false`, `retryable = false`, message contains "declined"
- **File:** `ProviderConnectorTest#providerA_hardDecline`

---

### TC-021: Provider A — Timeout (Retryable)
- **Class:** Regression
- **Layer:** Connector Unit Test
- **Input:** `amount = 200.55`
- **Expected:** `success = false`, `retryable = true`, message contains "timeout"
- **File:** `ProviderConnectorTest#providerA_transientFailure_isRetryable`

---

### TC-022: Provider B — Insufficient Balance (Non-Retryable)
- **Class:** Regression
- **Layer:** Connector Unit Test
- **Input:** `amount = 0.01`
- **Expected:** `success = false`, `retryable = false`
- **File:** `ProviderConnectorTest#providerB_insufficientBalance`

---

### TC-023: Provider B — Invalid VPA (Non-Retryable)
- **Class:** Regression
- **Layer:** Connector Unit Test
- **Input:** `amount = 300.77`
- **Expected:** `success = false`, `retryable = false`
- **File:** `ProviderConnectorTest#providerB_invalidVpa_nonRetryable`

---

### TC-024: Provider B — Network Error (Retryable)
- **Class:** Regression
- **Layer:** Connector Unit Test
- **Input:** `amount = 100.33`
- **Expected:** `success = false`, `retryable = true`
- **File:** `ProviderConnectorTest#providerB_networkError_retryable`

---

### TC-025: All Payment Methods Have Routing Rules
- **Class:** Regression
- **Layer:** Engine Unit Test
- **Input:** All `PaymentMethod` enum values
- **Expected:** No `RoutingException` thrown for any supported method
- **File:** `RoutingEngineTest#allPaymentMethodsHaveRoutes`

---

### TC-026: Empty Connector Registry Throws RoutingException
- **Class:** Regression
- **Layer:** Engine Unit Test
- **Input:** `RoutingEngine` initialized with empty connector list
- **Expected:** `RoutingException` thrown
- **File:** `RoutingEngineTest#missingConnectorThrowsRoutingException`

---

## Integration Points

| Component | Integrates With | Protocol | Notes |
|---|---|---|---|
| Controller | Service | In-process Java | Spring DI |
| Service | Repository | JPA/JDBC | PostgreSQL |
| Service | IdempotencyStore | Redis Commands | TTL = 24h |
| Service | RoutingEngine | In-process Java | Method → Provider |
| RoutingEngine | ProviderConnectors | In-process Java (HTTP in prod) | Simulated here |

---

## Input Parameters

### POST /api/v1/payments

| Field | Type | Required | Validation |
|---|---|---|---|
| `idempotencyKey` | String | ✅ | 8–128 chars |
| `merchantId` | String | ✅ | max 64 chars |
| `amount` | Decimal | ✅ | > 0, max 2 decimal places |
| `currency` | String | ✅ | ISO 4217 (3 uppercase letters) |
| `paymentMethod` | Enum | ✅ | CARD, UPI |
| `description` | String | ❌ | max 256 chars |

### GET /api/v1/payments/{paymentId}

| Field | Type | Required | Validation |
|---|---|---|---|
| `paymentId` | UUID | ✅ | Valid UUID format |

---

## Output Parameters (PaymentResponse)

| Field | Type | Description |
|---|---|---|
| `id` | UUID | Internal payment ID |
| `idempotencyKey` | String | Echo of request key |
| `merchantId` | String | Merchant identifier |
| `amount` | Decimal | Charge amount |
| `currency` | String | ISO 4217 code |
| `paymentMethod` | Enum | CARD / UPI |
| `status` | Enum | PENDING / PROCESSING / SUCCESS / FAILED / FAILED_PERMANENTLY |
| `assignedProvider` | String | PROVIDER_A / PROVIDER_B |
| `providerTransactionId` | String | Provider's reference (null on failure) |
| `attemptCount` | Integer | Number of attempts made |
| `failureReason` | String | Human-readable error (null on success) |
| `description` | String | Echo of request description |
| `createdAt` | DateTime | ISO 8601 |
| `updatedAt` | DateTime | ISO 8601 |

---

## Performance Considerations

| Metric | Target | Implementation |
|---|---|---|
| Idempotency check | < 5ms | Redis O(1) lookup |
| DB write (PENDING) | < 50ms | HikariCP connection pool (max 20) |
| Provider call | ~50ms (simulated) | Real: HTTP with timeout |
| End-to-end (success) | < 500ms | Measured via Actuator `/metrics` |
| Retry delay | 500ms → 1000ms | Exponential backoff |

**Metrics available at:** `GET /actuator/metrics/http.server.requests`

---

## AI Prompts Log (PROMPTS.md)

### Prompt 1 — Project Scaffolding
```
Design a Java 17 Spring Boot 3 payment orchestration system with:
- Two REST endpoints: POST /api/v1/payments, GET /api/v1/payments/{id}
- Routing: CARD → ProviderA, UPI → ProviderB
- Idempotency via Redis (24h TTL)
- Retry logic with exponential backoff (max 3 attempts)
- PostgreSQL persistence with JPA
- Proper exception hierarchy (PaymentNotFoundException, DuplicatePaymentException, RoutingException)
- OWASP-compliant error responses (no stack traces exposed)
Show me the complete project structure first.
```

### Prompt 2 — Provider Simulation
```
For the ProviderAConnector (CARD) and ProviderBConnector (UPI), implement
deterministic simulation logic based on amount values so I can test success,
hard failures, and retryable failures without a live PSP.
Make the simulation rules clearly documented in Javadoc.
```

### Prompt 3 — Retry Engine
```
Implement exponential backoff retry logic inside PaymentOrchestrationService.
The service should:
1. Attempt the charge up to N times (configurable)
2. Stop immediately on non-retryable errors
3. Wait retryDelayMs * 2^(attempt-1) between retries
4. Update payment status to PROCESSING before each attempt and save to DB
5. Set FAILED_PERMANENTLY after all attempts exhausted
```

### Prompt 4 — Test Suite
```
Write comprehensive JUnit 5 unit tests for:
- RoutingEngine: verify CARD→A, UPI→B, missing provider exception
- ProviderConnectors: success, hard decline, retryable failure
- PaymentOrchestrationService: happy path, idempotency, retry behavior
- PaymentController (MockMvc): 201 created, 404 not found, 400 validation errors
Classify each test as Sanity, Regression, or Integration.
```

### Prompt 5 — Documentation
```
Write complete test case documentation for the payment orchestration system including:
- Test case matrix with ID, classification, layer, input, expected output, file reference
- Functional requirements table
- Non-functional requirements table
- Input/output parameter tables
- Integration points diagram
- Performance considerations
```
