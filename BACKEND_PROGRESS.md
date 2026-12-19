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

- **Status**: Implemented & unit/security tested (wired to Phase 4 processing queue)
- **Migrations**: `V4__telemetry_ingestion.sql`

## Phase 4 – Log Processing and Telemetry Normalization

- **Status**: Implemented & unit/security tested (live PostgreSQL + Flyway execution pending local PostgreSQL/Docker Desktop startup)
- **Architecture**: Modular Monolith (`com.tracelens`)
- **Database Migration**: `V5__telemetry_processing_and_normalization.sql` (`telemetry_processing_records`, `normalized_logs`, `normalized_metrics`, `normalized_traces`)

### Package Structure Added in Phase 4

- `com.tracelens.controller.processing`: `TelemetryProcessingController` (`/api/v1/processing/status/{id}`, `/summary`, `/errors`, `/records`)
- `com.tracelens.commons.config`: `ProcessingProperties`, `AsyncProcessingConfig` (plus fixed `AppProperties` record definition)
- `com.tracelens.service.processing`: `TelemetryProcessingService`, `TelemetryProcessingCoordinator`, `TelemetryProcessingAsyncDispatcher`, `TelemetryProcessingEvent`, `TelemetryValidationService`, `TelemetryEnrichmentService`, `LogNormalizationService`, `MetricNormalizationService`, `TraceNormalizationService`, `TelemetryDeduplicationService`, `ProcessingQueryService`, `TelemetryRejectionException`
- `com.tracelens.repository.processing`: `TelemetryProcessingRecordRepository`, `NormalizedLogRepository`, `NormalizedMetricRepository`, `NormalizedTraceRepository`
- `com.tracelens.entity.processing`: `TelemetryProcessingRecord`, `NormalizedLog`, `NormalizedMetric`, `NormalizedTrace`, `ProcessingStatus`, `TelemetryType`
- `com.tracelens.response.processing`: `ProcessingRecordResponse`, `ProcessingStatusDetailResponse`, `ProcessingSummaryResponse`, `ProcessingErrorResponse`

### Completed Features

- [x] Telemetry processing lifecycle tracking (`RECEIVED`, `PENDING`, `PROCESSING`, `PROCESSED`, `FAILED`, `REJECTED`, `SKIPPED`) with timestamps, processing duration, retry counts, and error diagnostics (`telemetry_processing_records`)
- [x] Bounded async executor (`telemetryProcessingExecutor` with `queueCapacity`, `CallerRunsPolicy`, graceful shutdown) triggered after ingestion transaction commits, paired with scheduled recovery/retry polling and atomic `claimForProcessing` concurrency protection
- [x] Semantic validation & safe handling of untrusted telemetry inputs (`TelemetryValidationService`) without modifying or deleting raw telemetry when validation/processing fails
- [x] Log normalization (`LogNormalizationService`): severity mapping (`SEVERE` -> `ERROR`, `CRITICAL` -> `FATAL`, `WARNING` -> `WARN`, `VERBOSE` -> `TRACE`, etc.), UTC timestamp normalization, service/logger normalization, and verbatim raw message preservation (`normalized_logs`)
- [x] Metric normalization (`MetricNormalizationService`): metric name standardization, finite/non-negative counter checks, unambiguous duration (`ns`/`us`/`s`/`min`/`h` -> `ms`) and byte-size (`KB`/`KiB`/`MB`/`MiB`/`GB`/`GiB` -> `bytes`) unit conversions while preserving original values and units (`normalized_metrics`)
- [x] Trace & span normalization (`TraceNormalizationService`): UTC bounds, duration consistency validation, status mapping (`OK`, `ERROR`, `UNSET`), operation/service normalization, and non-merging span isolation (`normalized_traces`)
- [x] Deterministic SHA-256 deduplication within configurable window (`TelemetryDeduplicationService`) distinguishing duplicate submissions from legitimate repeated log messages at different timestamps/contexts
- [x] Authoritative DB metadata enrichment (`TelemetryEnrichmentService`) validating organization/application ownership against PostgreSQL without trusting telemetry-supplied tenant claims
- [x] Tenant-isolated monitoring REST APIs (`GET /api/v1/processing/status/{id}`, `GET /api/v1/processing/summary`, `GET /api/v1/processing/errors`, `GET /api/v1/processing/records`) restricted to JWT-authenticated `ADMIN`, `ENGINEER`, and `VIEWER` users

### Test & Build Results

- **Backend (`mvn clean test package`)**: **103/103 tests passed** (`0` failures, `0` errors, `0` skipped) and `tracelens-backend-0.1.0-SNAPSHOT.jar` packaged:
  - `GlobalExceptionHandlerTest`: 3/3
  - `PaginationUtilsTest`: 2/2
  - `ApplicationControllerSecurityTest`: 4/4
  - `AuthControllerTest`: 8/8
  - `HealthControllerTest`: 4/4
  - `TelemetryIngestionControllerSecurityTest`: 6/6
  - `TelemetryProcessingControllerSecurityTest`: 4/4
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
  - `ProcessingQueryServiceTest`: 2/2
  - `TelemetryDeduplicationAndProcessingServiceTest`: 4/4
  - `TelemetryNormalizationTest`: 5/5
  - `UserServiceTest`: 5/5

### Known Limitations & Pending Work

- Live PostgreSQL connectivity, Flyway `V1`–`V5` migration execution, and end-to-end HTTP verification against PostgreSQL remain pending local PostgreSQL or Docker Desktop (`com.docker.service`) startup.
- Phase 5 features (failure detection, anomaly detection, event correlation, incident creation, and Gemini AI root cause analysis) are intentionally deferred.
