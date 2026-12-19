package com.tracelens.entity.telemetry;

import com.tracelens.entity.application.EnvironmentType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Persisted application log event ingested via the TraceLens ingestion API.
 */
@Entity
@Table(name = "telemetry_logs")
public class TelemetryLog {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "application_id", nullable = false)
    private UUID applicationId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "event_timestamp", nullable = false)
    private Instant eventTimestamp;

    @Enumerated(EnumType.STRING)
    @Column(name = "level", nullable = false, length = 16)
    private LogLevel level;

    @Column(name = "message", nullable = false, columnDefinition = "TEXT")
    private String message;

    @Column(name = "logger_name", nullable = false, length = 255)
    private String loggerName;

    @Column(name = "service_name", nullable = false, length = 120)
    private String serviceName;

    @Enumerated(EnumType.STRING)
    @Column(name = "environment", nullable = false, length = 32)
    private EnvironmentType environment;

    @Column(name = "trace_id", length = 64)
    private String traceId;

    @Column(name = "span_id", length = 64)
    private String spanId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "metadata", columnDefinition = "jsonb")
    private Map<String, Object> metadata;

    @Column(name = "ingested_at", nullable = false, updatable = false)
    private Instant ingestedAt;

    protected TelemetryLog() {
    }

    public TelemetryLog(
            UUID applicationId,
            UUID organizationId,
            Instant eventTimestamp,
            LogLevel level,
            String message,
            String loggerName,
            String serviceName,
            EnvironmentType environment,
            String traceId,
            String spanId,
            Map<String, Object> metadata
    ) {
        this.applicationId = applicationId;
        this.organizationId = organizationId;
        this.eventTimestamp = eventTimestamp;
        this.level = level;
        this.message = message;
        this.loggerName = loggerName;
        this.serviceName = serviceName;
        this.environment = environment;
        this.traceId = traceId;
        this.spanId = spanId;
        this.metadata = metadata;
    }

    @PrePersist
    void onCreate() {
        if (this.ingestedAt == null) {
            this.ingestedAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getApplicationId() {
        return applicationId;
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public Instant getEventTimestamp() {
        return eventTimestamp;
    }

    public LogLevel getLevel() {
        return level;
    }

    public String getMessage() {
        return message;
    }

    public String getLoggerName() {
        return loggerName;
    }

    public String getServiceName() {
        return serviceName;
    }

    public EnvironmentType getEnvironment() {
        return environment;
    }

    public String getTraceId() {
        return traceId;
    }

    public String getSpanId() {
        return spanId;
    }

    public Map<String, Object> getMetadata() {
        return metadata;
    }

    public Instant getIngestedAt() {
        return ingestedAt;
    }
}
