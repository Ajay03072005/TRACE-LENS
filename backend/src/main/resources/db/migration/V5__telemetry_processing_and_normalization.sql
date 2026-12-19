-- Phase 4: Log Processing and Telemetry Normalization

CREATE TABLE telemetry_processing_records (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations (id) ON DELETE CASCADE,
    application_id UUID NOT NULL REFERENCES applications (id) ON DELETE CASCADE,
    telemetry_type VARCHAR(16) NOT NULL CHECK (telemetry_type IN ('LOG', 'METRIC', 'TRACE', 'SPAN')),
    source_record_id UUID NOT NULL,
    fingerprint_hash VARCHAR(64),
    status VARCHAR(20) NOT NULL CHECK (
        status IN ('RECEIVED', 'PENDING', 'PROCESSING', 'PROCESSED', 'FAILED', 'REJECTED', 'SKIPPED')
    ),
    error_reason VARCHAR(1000),
    retry_count INTEGER NOT NULL DEFAULT 0,
    started_at TIMESTAMPTZ,
    completed_at TIMESTAMPTZ,
    processing_duration_ms BIGINT,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_processing_source_record UNIQUE (telemetry_type, source_record_id)
);

CREATE INDEX idx_processing_org_status_created
    ON telemetry_processing_records (organization_id, status, created_at DESC);

CREATE INDEX idx_processing_app_status_created
    ON telemetry_processing_records (application_id, status, created_at DESC);

CREATE INDEX idx_processing_dedup_lookup
    ON telemetry_processing_records (application_id, telemetry_type, fingerprint_hash, status, completed_at DESC);

CREATE INDEX idx_processing_pending_retry
    ON telemetry_processing_records (status, retry_count, updated_at);

CREATE TABLE normalized_logs (
    id UUID PRIMARY KEY,
    processing_record_id UUID NOT NULL UNIQUE REFERENCES telemetry_processing_records (id) ON DELETE CASCADE,
    raw_log_id UUID NOT NULL UNIQUE REFERENCES telemetry_logs (id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations (id) ON DELETE CASCADE,
    application_id UUID NOT NULL REFERENCES applications (id) ON DELETE CASCADE,
    application_name VARCHAR(120) NOT NULL,
    original_level VARCHAR(32) NOT NULL,
    normalized_level VARCHAR(16) NOT NULL CHECK (normalized_level IN ('TRACE', 'DEBUG', 'INFO', 'WARN', 'ERROR', 'FATAL')),
    original_timestamp_utc TIMESTAMPTZ NOT NULL,
    normalized_timestamp_utc TIMESTAMPTZ NOT NULL,
    service_name VARCHAR(120) NOT NULL,
    normalized_service_name VARCHAR(120) NOT NULL,
    environment VARCHAR(32) NOT NULL CHECK (environment IN ('DEVELOPMENT', 'TESTING', 'STAGING', 'PRODUCTION')),
    logger_name VARCHAR(255) NOT NULL,
    normalized_logger_name VARCHAR(255) NOT NULL,
    trace_id VARCHAR(64),
    span_id VARCHAR(64),
    message TEXT NOT NULL,
    enriched_metadata JSONB,
    ingestion_source VARCHAR(64) NOT NULL,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_norm_logs_org_app_ts
    ON normalized_logs (organization_id, application_id, normalized_timestamp_utc DESC);

CREATE INDEX idx_norm_logs_org_level_ts
    ON normalized_logs (organization_id, normalized_level, normalized_timestamp_utc DESC);

CREATE INDEX idx_norm_logs_app_trace
    ON normalized_logs (application_id, trace_id);

CREATE TABLE normalized_metrics (
    id UUID PRIMARY KEY,
    processing_record_id UUID NOT NULL UNIQUE REFERENCES telemetry_processing_records (id) ON DELETE CASCADE,
    raw_metric_id UUID NOT NULL UNIQUE REFERENCES telemetry_metrics (id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations (id) ON DELETE CASCADE,
    application_id UUID NOT NULL REFERENCES applications (id) ON DELETE CASCADE,
    application_name VARCHAR(120) NOT NULL,
    original_name VARCHAR(160) NOT NULL,
    normalized_name VARCHAR(160) NOT NULL,
    metric_type VARCHAR(20) NOT NULL CHECK (metric_type IN ('COUNTER', 'GAUGE', 'HISTOGRAM', 'SUMMARY')),
    original_value DOUBLE PRECISION NOT NULL,
    normalized_value DOUBLE PRECISION NOT NULL,
    original_unit VARCHAR(40),
    normalized_unit VARCHAR(40),
    normalized_timestamp_utc TIMESTAMPTZ NOT NULL,
    service_name VARCHAR(120) NOT NULL,
    normalized_service_name VARCHAR(120) NOT NULL,
    environment VARCHAR(32) NOT NULL CHECK (environment IN ('DEVELOPMENT', 'TESTING', 'STAGING', 'PRODUCTION')),
    enriched_labels JSONB,
    ingestion_source VARCHAR(64) NOT NULL,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_norm_metrics_org_app_name_ts
    ON normalized_metrics (organization_id, application_id, normalized_name, normalized_timestamp_utc DESC);

CREATE TABLE normalized_traces (
    id UUID PRIMARY KEY,
    processing_record_id UUID NOT NULL UNIQUE REFERENCES telemetry_processing_records (id) ON DELETE CASCADE,
    raw_trace_id UUID NOT NULL REFERENCES telemetry_traces (id) ON DELETE CASCADE,
    raw_span_id UUID NOT NULL UNIQUE REFERENCES telemetry_spans (id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations (id) ON DELETE CASCADE,
    application_id UUID NOT NULL REFERENCES applications (id) ON DELETE CASCADE,
    application_name VARCHAR(120) NOT NULL,
    trace_id VARCHAR(64) NOT NULL,
    span_id VARCHAR(64) NOT NULL,
    parent_span_id VARCHAR(64),
    original_operation_name VARCHAR(255) NOT NULL,
    normalized_operation_name VARCHAR(255) NOT NULL,
    service_name VARCHAR(120) NOT NULL,
    normalized_service_name VARCHAR(120) NOT NULL,
    environment VARCHAR(32) NOT NULL CHECK (environment IN ('DEVELOPMENT', 'TESTING', 'STAGING', 'PRODUCTION')),
    start_time_utc TIMESTAMPTZ NOT NULL,
    end_time_utc TIMESTAMPTZ NOT NULL,
    original_duration_ms BIGINT NOT NULL,
    normalized_duration_ms BIGINT NOT NULL,
    original_status VARCHAR(32) NOT NULL,
    normalized_status VARCHAR(16) NOT NULL CHECK (normalized_status IN ('OK', 'ERROR', 'UNSET')),
    enriched_attributes JSONB,
    ingestion_source VARCHAR(64) NOT NULL,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_norm_traces_org_app_trace_start
    ON normalized_traces (organization_id, application_id, trace_id, start_time_utc);

CREATE INDEX idx_norm_traces_org_status_processed
    ON normalized_traces (organization_id, normalized_status, processed_at DESC);
