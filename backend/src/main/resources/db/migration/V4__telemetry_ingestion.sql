-- TraceLens Phase 3 Migration: Universal Telemetry Ingestion (Logs, Metrics, Traces, Spans)

CREATE TABLE telemetry_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    application_id UUID NOT NULL,
    organization_id UUID NOT NULL,
    event_timestamp TIMESTAMPTZ NOT NULL,
    level VARCHAR(16) NOT NULL,
    message TEXT NOT NULL,
    logger_name VARCHAR(255) NOT NULL,
    service_name VARCHAR(120) NOT NULL,
    environment VARCHAR(32) NOT NULL,
    trace_id VARCHAR(64),
    span_id VARCHAR(64),
    metadata JSONB,
    ingested_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_telemetry_logs_application FOREIGN KEY (application_id) REFERENCES applications(id) ON DELETE CASCADE,
    CONSTRAINT fk_telemetry_logs_organization FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT,
    CONSTRAINT chk_telemetry_logs_level CHECK (level IN ('TRACE', 'DEBUG', 'INFO', 'WARN', 'ERROR', 'FATAL')),
    CONSTRAINT chk_telemetry_logs_environment CHECK (environment IN ('DEVELOPMENT', 'TESTING', 'STAGING', 'PRODUCTION'))
);

CREATE INDEX idx_telemetry_logs_app_ts ON telemetry_logs (application_id, event_timestamp DESC);
CREATE INDEX idx_telemetry_logs_org_ts ON telemetry_logs (organization_id, event_timestamp DESC);
CREATE INDEX idx_telemetry_logs_app_level_ts ON telemetry_logs (application_id, level, event_timestamp DESC);
CREATE INDEX idx_telemetry_logs_trace_id ON telemetry_logs (trace_id) WHERE trace_id IS NOT NULL;

CREATE TABLE telemetry_metrics (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    application_id UUID NOT NULL,
    organization_id UUID NOT NULL,
    metric_name VARCHAR(160) NOT NULL,
    metric_type VARCHAR(20) NOT NULL,
    metric_value DOUBLE PRECISION NOT NULL,
    metric_timestamp TIMESTAMPTZ NOT NULL,
    unit VARCHAR(40),
    service_name VARCHAR(120) NOT NULL,
    environment VARCHAR(32) NOT NULL,
    labels JSONB,
    ingested_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_telemetry_metrics_application FOREIGN KEY (application_id) REFERENCES applications(id) ON DELETE CASCADE,
    CONSTRAINT fk_telemetry_metrics_organization FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT,
    CONSTRAINT chk_telemetry_metrics_type CHECK (metric_type IN ('COUNTER', 'GAUGE', 'HISTOGRAM', 'SUMMARY')),
    CONSTRAINT chk_telemetry_metrics_environment CHECK (environment IN ('DEVELOPMENT', 'TESTING', 'STAGING', 'PRODUCTION'))
);

CREATE INDEX idx_telemetry_metrics_app_ts ON telemetry_metrics (application_id, metric_timestamp DESC);
CREATE INDEX idx_telemetry_metrics_org_name_ts ON telemetry_metrics (organization_id, metric_name, metric_timestamp DESC);

CREATE TABLE telemetry_traces (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    application_id UUID NOT NULL,
    organization_id UUID NOT NULL,
    trace_id VARCHAR(64) NOT NULL,
    service_name VARCHAR(120) NOT NULL,
    root_operation VARCHAR(255),
    start_time TIMESTAMPTZ NOT NULL,
    end_time TIMESTAMPTZ NOT NULL,
    duration_ms BIGINT NOT NULL,
    status VARCHAR(16) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_telemetry_traces_application FOREIGN KEY (application_id) REFERENCES applications(id) ON DELETE CASCADE,
    CONSTRAINT fk_telemetry_traces_organization FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT,
    CONSTRAINT uq_telemetry_traces_app_trace UNIQUE (application_id, trace_id),
    CONSTRAINT chk_telemetry_traces_status CHECK (status IN ('OK', 'ERROR', 'UNSET')),
    CONSTRAINT chk_telemetry_traces_duration CHECK (duration_ms >= 0)
);

CREATE INDEX idx_telemetry_traces_app_start ON telemetry_traces (application_id, start_time DESC);
CREATE INDEX idx_telemetry_traces_org_start ON telemetry_traces (organization_id, start_time DESC);
CREATE INDEX idx_telemetry_traces_trace_id ON telemetry_traces (trace_id);

CREATE TABLE telemetry_spans (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    trace_record_id UUID NOT NULL,
    application_id UUID NOT NULL,
    organization_id UUID NOT NULL,
    trace_id VARCHAR(64) NOT NULL,
    span_id VARCHAR(64) NOT NULL,
    parent_span_id VARCHAR(64),
    operation_name VARCHAR(255) NOT NULL,
    service_name VARCHAR(120) NOT NULL,
    start_time TIMESTAMPTZ NOT NULL,
    end_time TIMESTAMPTZ NOT NULL,
    duration_ms BIGINT NOT NULL,
    status VARCHAR(16) NOT NULL,
    attributes JSONB,
    ingested_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_telemetry_spans_trace FOREIGN KEY (trace_record_id) REFERENCES telemetry_traces(id) ON DELETE CASCADE,
    CONSTRAINT fk_telemetry_spans_application FOREIGN KEY (application_id) REFERENCES applications(id) ON DELETE CASCADE,
    CONSTRAINT fk_telemetry_spans_organization FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT,
    CONSTRAINT uq_telemetry_spans_app_trace_span UNIQUE (application_id, trace_id, span_id),
    CONSTRAINT chk_telemetry_spans_status CHECK (status IN ('OK', 'ERROR', 'UNSET')),
    CONSTRAINT chk_telemetry_spans_duration CHECK (duration_ms >= 0)
);

CREATE INDEX idx_telemetry_spans_trace_record ON telemetry_spans (trace_record_id);
CREATE INDEX idx_telemetry_spans_app_start ON telemetry_spans (application_id, start_time DESC);
CREATE INDEX idx_telemetry_spans_trace_id ON telemetry_spans (trace_id);
