# TraceLens Backend

Spring Boot modular monolith backend for **TraceLens** — AI-Powered Software Failure Detection and Root Cause Analysis Platform.

## Architecture

- **Architecture style**: Modular Monolith (`com.tracelens`)
- **Runtime**: Java 17, Spring Boot 3.4.6, Maven
- **Data & Migrations**: PostgreSQL 16, Spring Data JPA (`ddl-auto: validate`), Flyway (`classpath:db/migration`)
- **Security**:
  - **User Authentication (`SecurityFilterChain` `@Order(2)`)**: Stateless Spring Security, HS256 JWT access tokens, SHA-256 hashed refresh tokens with family-based rotation and reuse detection, HttpOnly refresh cookies (`X-Auth-Transport: cookie`) + JSON body fallback, BCrypt (strength 12), method-level RBAC (`ADMIN`, `ENGINEER`, `VIEWER`), organization-level multi-tenant isolation (`OrganizationAccessValidator`), and fixed-window login brute-force rate limiting.
  - **Telemetry Ingestion Authentication (`SecurityFilterChain` `@Order(1)` for `/api/v1/ingest/**`)**: Separate `ApiKeyAuthenticationFilter` + `ApiKeyAuthenticationService` authenticating `tl_live_...` keys via `X-TraceLens-Key` (or `Authorization: ApiKey ...`) by SHA-256 hash lookup, revocation/expiration checks, active-application checks, `last_used_at` tracking, and per-key rate limiting. User JWT Bearer tokens are not accepted on ingestion endpoints, and API keys are not accepted on user endpoints.
  - **Integration Credentials**: Sensitive fields inside integration configuration JSON are encrypted at rest with AES-256-GCM (`IntegrationSecretCipher`) using `INTEGRATION_ENCRYPTION_KEY` and masked in all API responses.

### Package Layout

```text
com.tracelens
├── controller
│   ├── HealthController.java
│   ├── auth/
│   ├── user/
│   ├── application/
│   └── ingestion/          # TelemetryIngestionController (/api/v1/ingest/logs, /metrics, /traces)
├── commons
│   ├── config/             # AppProperties, CorsConfig
│   ├── exception/          # ErrorCode, BaseException hierarchy, GlobalExceptionHandler
│   ├── constants/          # ApiConstants
│   ├── util/               # PaginationUtils, RequestCorrelationFilter, TokenHashUtils
│   └── validation/         # @StrongPassword validator
├── service
│   ├── HealthService.java
│   ├── auth/
│   ├── user/
│   ├── application/
│   └── ingestion/          # LogIngestionService, MetricIngestionService, TraceIngestionService, TelemetryIngestionSupport, IngestionRateLimiterService
├── repository
│   ├── auth/
│   ├── user/
│   ├── application/
│   └── telemetry/          # TelemetryLogRepository, TelemetryMetricRepository, TelemetryTraceRepository, TelemetrySpanRepository
├── entity
│   ├── auth/
│   ├── user/
│   ├── application/
│   └── telemetry/          # TelemetryLog, TelemetryMetric, TelemetryTrace, TelemetrySpan, LogLevel, MetricType, SpanStatus
├── request
│   ├── auth/
│   ├── user/
│   ├── application/
│   └── ingestion/          # LogEventRequest, MetricEventRequest, TraceSpanEventRequest
├── response
│   ├── auth/
│   ├── user/
│   ├── application/
│   └── ingestion/          # TelemetryIngestionResponse, IngestionRecordError
└── security
    ├── config/
    ├── filter/
    ├── jwt/
    ├── principal/
    ├── handler/
    └── apikey/             # ApplicationApiKeyContext, ApiKeyAuthenticationToken, ApiKeyAuthenticationFilter
```

## Prerequisites

- **Java**: JDK 17+
- **Maven**: 3.9+
- **PostgreSQL**: 16+ (or Docker / Docker Compose)

## Setup Instructions

### 1. Configure environment variables

Create `backend/.env` from `backend/.env.example` (never commit `.env`):

```sh
cd backend
cp .env.example .env
```

Set `DB_PASSWORD`, `JWT_SECRET`, and `INTEGRATION_ENCRYPTION_KEY` (each secret requires at least 32 bytes / 256 bits, e.g., `openssl rand -base64 48`). Review ingestion limits (`INGESTION_MAX_BATCH_SIZE`, `INGESTION_MAX_PAYLOAD_BYTES`, `INGESTION_RATE_LIMIT_MAX_REQUESTS`, `INGESTION_RATE_LIMIT_WINDOW_SECONDS`).

### 2. Start PostgreSQL

```sh
cd backend
docker compose --env-file .env up -d
```

### 3. Build and run automated tests

```sh
cd backend
mvn test
```

### 4. Run the application

PowerShell:

```powershell
cd backend
Get-Content .env | ForEach-Object {
  if ($_ -match '^\s*([^#][^=]+)=(.*)$') {
    [Environment]::SetEnvironmentVariable($matches[1].Trim(), $matches[2].Trim(), 'Process')
  }
}
mvn spring-boot:run
```

Flyway applies `V1__init_foundation.sql`, `V2__auth_and_users.sql`, `V3__applications_and_integrations.sql`, and `V4__telemetry_ingestion.sql` automatically at startup, and Hibernate validates the schema (`ddl-auto: validate`).

---

## Telemetry Ingestion API (Phase 3)

All `/api/v1/ingest/**` endpoints require an active application API key passed in `X-TraceLens-Key: tl_live_...` (or `Authorization: ApiKey tl_live_...`). Every ingested record's `applicationId` must match the application that owns the API key.

Each endpoint accepts either a single JSON event object, a JSON array of events, or a wrapper object (`{ "logs": [...] }`, `{ "metrics": [...] }`, `{ "spans": [...] }`, or `{ "events": [...] }`).

### 1. Log Ingestion — `POST /api/v1/ingest/logs`

Supported levels: `TRACE`, `DEBUG`, `INFO`, `WARN`, `ERROR`, `FATAL`.

```sh
curl -i -X POST http://localhost:8080/api/v1/ingest/logs \
  -H "Content-Type: application/json" \
  -H "X-TraceLens-Key: tl_live_YOUR_KEY" \
  -d '{
    "logs": [
      {
        "timestamp": "2026-12-19T12:00:00Z",
        "level": "ERROR",
        "message": "Payment provider timed out after 3000ms",
        "loggerName": "com.acme.checkout.PaymentClient",
        "serviceName": "checkout-api",
        "environment": "PRODUCTION",
        "applicationId": "00000000-0000-0000-0000-000000000000",
        "traceId": "tr_8f2a91c4",
        "spanId": "sp_child_1",
        "metadata": {
          "httpStatus": 504,
          "attempt": 2
        }
      }
    ]
  }'
```

### 2. Metrics Ingestion — `POST /api/v1/ingest/metrics`

Supported metric types: `COUNTER`, `GAUGE`, `HISTOGRAM`, `SUMMARY`.

```sh
curl -i -X POST http://localhost:8080/api/v1/ingest/metrics \
  -H "Content-Type: application/json" \
  -H "X-TraceLens-Key: tl_live_YOUR_KEY" \
  -d '{
    "metrics": [
      {
        "metricName": "http.server.requests",
        "metricType": "COUNTER",
        "value": 124.0,
        "timestamp": "2026-12-19T12:00:00Z",
        "unit": "count",
        "serviceName": "checkout-api",
        "environment": "PRODUCTION",
        "applicationId": "00000000-0000-0000-0000-000000000000",
        "labels": {
          "method": "POST",
          "status": "500"
        }
      }
    ]
  }'
```

### 3. Distributed Trace Ingestion — `POST /api/v1/ingest/traces`

Supported statuses: `OK`, `ERROR`, `UNSET`. Duplicate `(applicationId, traceId, spanId)` spans are rejected safely without failing valid spans in the same batch.

```sh
curl -i -X POST http://localhost:8080/api/v1/ingest/traces \
  -H "Content-Type: application/json" \
  -H "X-TraceLens-Key: tl_live_YOUR_KEY" \
  -d '{
    "spans": [
      {
        "traceId": "tr_8f2a91c4",
        "spanId": "sp_root",
        "operationName": "POST /v1/checkout",
        "serviceName": "api-gateway",
        "startTime": "2026-12-19T12:00:00.000Z",
        "endTime": "2026-12-19T12:00:00.842Z",
        "duration": 842,
        "status": "OK",
        "applicationId": "00000000-0000-0000-0000-000000000000"
      },
      {
        "traceId": "tr_8f2a91c4",
        "spanId": "sp_child_1",
        "parentSpanId": "sp_root",
        "operationName": "payment.authorize",
        "serviceName": "payment-gateway",
        "startTime": "2026-12-19T12:00:00.200Z",
        "endTime": "2026-12-19T12:00:00.712Z",
        "duration": 512,
        "status": "ERROR",
        "attributes": {
          "provider": "stripe"
        },
        "applicationId": "00000000-0000-0000-0000-000000000000"
      }
    ]
  }'
```

Example response:

```json
{
  "success": true,
  "message": "Telemetry ingestion completed",
  "data": {
    "received": 2,
    "accepted": 2,
    "rejected": 0
  },
  "timestamp": "2026-12-19T12:00:01.050Z",
  "requestId": "..."
}
```
