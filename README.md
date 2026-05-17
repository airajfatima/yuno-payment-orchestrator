# Yuno Payment Orchestrator

A simplified **Payment Orchestration System** built with Java 17 + Spring Boot 3, implementing routing, retry/failover, idempotency, and full payment lifecycle tracking.

---

## Architecture

```
Client (REST)
     │
     ▼
PaymentController          ← Input validation, HTTP mapping
     │
     ▼
PaymentOrchestrationService  ← Core orchestration logic
     │
     ├─► IdempotencyStore (Redis)  ← Duplicate request detection
     │
     ├─► RoutingEngine             ← Method → Provider routing
     │         │
     │         ├─► ProviderAConnector  (CARD payments)
     │         └─► ProviderBConnector  (UPI payments)
     │
     └─► PaymentRepository (PostgreSQL)  ← Persistence
```

### Routing Rules
| Payment Method | Provider |
|---|---|
| `CARD` | Provider A |
| `UPI` | Provider B |

---

## Tech Stack

| Layer | Technology |
|---|---|
| Language | Java 17 |
| Framework | Spring Boot 3.2 |
| Database | PostgreSQL 15 |
| Cache / Idempotency | Redis 7 |
| ORM | Spring Data JPA / Hibernate |
| Validation | Jakarta Bean Validation |
| Testing | JUnit 5, Mockito, MockMvc |
| Containerization | Docker + Docker Compose |

---

## Installation & Setup

### Prerequisites
- Java 17+
- Maven 3.8+
- Docker & Docker Compose

### Option 1: Docker Compose (Recommended)

```bash
# Clone the repository
git clone https://github.com/your-username/yuno-payment-orchestrator.git
cd yuno-payment-orchestrator

# Start all services (PostgreSQL + Redis + App)
docker-compose up --build

# App will be available at http://localhost:8080
```

### Option 2: Run Locally

```bash
# 1. Start infrastructure only
docker-compose up postgres redis -d

# 2. Build the application
mvn clean install -DskipTests

# 3. Run
java -jar target/payment-orchestrator-1.0.0.jar
```

### Option 3: Maven Spring Boot Plugin

```bash
docker-compose up postgres redis -d
mvn spring-boot:run
```

---

## Running Tests

```bash
# All tests (unit + integration)
mvn test

# Specific test class
mvn test -Dtest=PaymentOrchestrationServiceTest

# With coverage report
mvn test jacoco:report
# Report: target/site/jacoco/index.html
```

Tests use **H2 in-memory database** and embedded Redis — no external services needed.

---

## API Reference

### Create Payment

```
POST /api/v1/payments
Content-Type: application/json

{
  "idempotencyKey": "merchant-order-12345",
  "merchantId": "merchant-001",
  "amount": 1500.00,
  "currency": "INR",
  "paymentMethod": "CARD",
  "description": "Order #12345 - Electronics"
}
```

**Response 201 Created:**
```json
{
  "id": "a1b2c3d4-...",
  "idempotencyKey": "merchant-order-12345",
  "merchantId": "merchant-001",
  "amount": 1500.00,
  "currency": "INR",
  "paymentMethod": "CARD",
  "status": "SUCCESS",
  "assignedProvider": "PROVIDER_A",
  "providerTransactionId": "PROVIDER_A-TXN-ABC123DEF456GHI7",
  "attemptCount": 1,
  "failureReason": null,
  "createdAt": "2025-01-01T10:00:00",
  "updatedAt": "2025-01-01T10:00:00.123"
}
```

### Fetch Payment

```
GET /api/v1/payments/{paymentId}
```

**Response 200 OK:** (same structure as above)

### Payment Status Values

| Status | Meaning |
|---|---|
| `PENDING` | Created, not yet processed |
| `PROCESSING` | Dispatched to provider |
| `SUCCESS` | Provider confirmed charge |
| `FAILED` | Transient failure (may retry) |
| `FAILED_PERMANENTLY` | All retries exhausted |

---

## Idempotency

Every request **must** include a unique `idempotencyKey`. If the same key is sent twice:
1. Redis is checked first (O(1) lookup)
2. DB is checked as a race-condition guard
3. The **existing** payment is returned without re-processing

**24-hour TTL** on idempotency keys (industry standard).

---

## Retry & Failover

- **Max attempts:** 3 (configurable via `payment.retry.max-attempts`)
- **Backoff:** Exponential — 500ms, 1000ms
- **Retryable errors:** Network timeouts, gateway unavailability
- **Non-retryable:** Card declined, insufficient funds, invalid VPA

---

## Provider Simulation

Since no live PSP is available, providers simulate responses:

**Provider A (CARD):**
| Amount ends with | Outcome |
|---|---|
| `.99` | Hard decline (non-retryable) |
| `.55` | Gateway timeout (retryable) |
| anything else | Success |

**Provider B (UPI):**
| Amount | Outcome |
|---|---|
| `0.01` | Insufficient balance (non-retryable) |
| ends with `.77` | Invalid VPA (non-retryable) |
| ends with `.33` | Network error (retryable) |
| anything else | Success |

---

## Configuration

Key settings in `application.yml`:

```yaml
payment:
  retry:
    max-attempts: 3
    delay-ms: 500

spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/payments_db
  data:
    redis:
      host: localhost
      port: 6379
```

Override via environment variables: `DB_USERNAME`, `DB_PASSWORD`, `REDIS_HOST`, `REDIS_PORT`

---

## Health & Metrics

```
GET /actuator/health     → Application health
GET /actuator/metrics    → JVM + HTTP metrics
GET /actuator/prometheus → Prometheus scrape endpoint
```

---

## Security Considerations (OWASP)

- Non-root Docker user
- No stack traces exposed in error responses (`server.error.include-stacktrace: never`)
- Input validation on all endpoints
- Parameterized queries via JPA (no SQL injection risk)
- Secrets via environment variables (not hardcoded)

---

## AI Prompts Used (Vibe Coding Log)

See [PROMPTS.md](PROMPTS.md) for all prompts used during development.
