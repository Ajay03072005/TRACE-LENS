# TraceLens Backend Progress

## Phase 0 – Backend Foundation

- **Status**: Complete (automated tests and JAR packaging verified)
- **Migrations**: `V1__init_foundation.sql`

## Phase 1 – Authentication and Authorization

- **Status**: Implemented & unit/security tested
- **Migrations**: `V2__auth_and_users.sql`

## Phase 2 – Application Management and Integration

- **Status**: Implemented & unit/security tested
- **Migrations**: `V3__applications_and_integrations.sql`

## Phase 3 – Universal Telemetry and Log Ingestion

- **Status**: Implemented & unit/security tested (live PostgreSQL + Flyway execution pending local PostgreSQL/Docker Desktop startup)
- **Architecture**: Modular Monolith (`com.tracelens`)
- **Database Migration**: `V4__telemetry_ingestion.sql` (`telemetry_logs`, `telemetry_metrics`, `telemetry_traces`, `telemetry_spans`)

### Package Structure Added in Phase 3

- `com.tracelens.controller.ingestion`: `TelemetryIngestionController`
- `com.tracelens.service.ingestion`: `LogIngestionService`, `MetricIngestionService`, `TraceIngestionService`, `TelemetryIngestionSupport`, `IngestionRateLimiterService`
- `com.tracelens.repository.telemetry`: `TelemetryLogRepository`, `TelemetryMetricRepository`, `TelemetryTraceRepository`, `TelemetrySpanRepository`
- `com.tracelens.entity.telemetry`: `TelemetryLog`, `TelemetryMetric`, `TelemetryTrace`, `TelemetrySpan`, `LogLevel`, `MetricType`, `SpanStatus`
- `com.tracelens.request.ingestion`: `LogEventRequest`, `MetricEventRequest`, `TraceSpanEventRequest`
- `com.tracelens.response.ingestion`: `TelemetryIngestionResponse`, `IngestionRecordError`
- `com.tracelens.security.apikey`: `ApiKeyAuthenticationFilter`, `ApiKeyAuthenticationToken` (paired with Phase 2 `ApplicationApiKeyContext`)

### Completed Features

- [x] Isolated API-key security filter chain (`@Order(1)` for `/api/v1/ingest/**`) rejecting user JWT Bearer tokens on ingestion endpoints and rejecting API keys on user/management endpoints
- [x] Universal JSON log ingestion (`POST /api/v1/ingest/logs`) supporting single events and batches (`TRACE`–`FATAL`, optional `traceId`/`spanId`, bounded `JSONB` `metadata`)
- [x] Universal metric ingestion (`POST /api/v1/ingest/metrics`) supporting `COUNTER`, `GAUGE`, `HISTOGRAM`, `SUMMARY`, finite value validation, and `JSONB` `labels`
- [x] Distributed trace & span ingestion (`POST /api/v1/ingest/traces`) supporting parent-child spans, trace bound rollup (`telemetry_traces`), `JSONB` `attributes`, and batch duplicate span rejection (`uq_telemetry_spans_app_trace_span`)
- [x] Per-record partial-failure validation (`received`, `accepted`, `rejected`, `errors`), batch size & byte payload limits (`413 PAYLOAD_TOO_LARGE`), per-API-key rate limiting (`429 TOO_MANY_REQUESTS`), cross-organization rejection (`403 FORBIDDEN`), and `applications.last_ingested_at` updates
- [x] Hibernate JDBC batching (`batch_size=50`, `order_inserts=true`, `order_updates=true`)

### Test & Build Results

- **Backend (`mvn clean test package`)**: **88/88 tests passed** (`0` failures, `0` errors, `0` skipped) and `tracelens-backend-0.1.0-SNAPSHOT.jar` packaged:
  - `GlobalExceptionHandlerTest`: 3/3
  - `PaginationUtilsTest`: 2/2
  - `ApplicationControllerSecurityTest`: 4/4
  - `AuthControllerTest`: 8/8
  - `HealthControllerTest`: 4/4
  - `TelemetryIngestionControllerSecurityTest`: 6/6
  - `UserControllerSecurityTest`: 6/6
  - `JwtTokenProviderTest`: 4/4
  - `ApplicationApiKeyServiceTest`: 5/5
  - `ApplicationConnectionStatusServiceTest`: 5/5
  - `ApplicationServiceTest`: 7/7
  - `IntegrationServiceTest`: 4/4
  - `AuthServiceTest`: 5/5
  - `PasswordResetServiceTest`: 5/5
  - `RefreshTokenServiceTest`: 4/4
  - `LogIngestionServiceTest`: 5/5
  - `MetricIngestionServiceTest`: 3/3
  - `TraceIngestionServiceTest`: 3/3
  - `UserServiceTest`: 5/5

### Known Limitations & Pending Work

- Live PostgreSQL connectivity, Flyway `V1`–`V4` migration execution, and end-to-end HTTP `curl` verification against PostgreSQL remain pending local PostgreSQL or Docker Desktop (`com.docker.service`) startup.
- Phase 3 implements JSON REST ingestion endpoints; live OpenTelemetry Collector/OTLP, Grafana Loki, Elasticsearch, and file-tail adapters plus Phase 4+ processing, failure detection, incidents, and Gemini AI RCA are intentionally deferred.
