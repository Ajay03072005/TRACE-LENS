package com.tracelens.entity.processing;

import com.tracelens.entity.application.EnvironmentType;
import com.tracelens.entity.telemetry.LogLevel;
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
 * Normalized and enriched log record derived from raw {@code telemetry_logs} without mutating raw history.
 */
@Entity
@Table(name = "normalized_logs")
public class NormalizedLog {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "processing_record_id", nullable = false, unique = true)
    private UUID processingRecordId;

    @Column(name = "raw_log_id", nullable = false, unique = true)
    private UUID rawLogId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "application_id", nullable = false)
    private UUID applicationId;

    @Column(name = "application_name", nullable = false, length = 120)
    private String applicationName;

    @Column(name = "original_level", nullable = false, length = 32)
    private String originalLevel;

    @Enumerated(EnumType.STRING)
    @Column(name = "normalized_level", nullable = false, length = 16)
    private LogLevel normalizedLevel;

    @Column(name = "original_timestamp_utc", nullable = false)
    private Instant originalTimestampUtc;

    @Column(name = "normalized_timestamp_utc", nullable = false)
    private Instant normalizedTimestampUtc;

    @Column(name = "service_name", nullable = false, length = 120)
    private String serviceName;

    @Column(name = "normalized_service_name", nullable = false, length = 120)
    private String normalizedServiceName;

    @Enumerated(EnumType.STRING)
    @Column(name = "environment", nullable = false, length = 32)
    private EnvironmentType environment;

    @Column(name = "logger_name", nullable = false, length = 255)
    private String loggerName;

    @Column(name = "normalized_logger_name", nullable = false, length = 255)
    private String normalizedLoggerName;

    @Column(name = "trace_id", length = 64)
    private String traceId;

    @Column(name = "span_id", length = 64)
    private String spanId;

    @Column(name = "message", nullable = false, columnDefinition = "TEXT")
    private String message;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "enriched_metadata", columnDefinition = "jsonb")
    private Map<String, Object> enrichedMetadata;

    @Column(name = "ingestion_source", nullable = false, length = 64)
    private String ingestionSource;

    @Column(name = "processed_at", nullable = false, updatable = false)
    private Instant processedAt;

    protected NormalizedLog() {
    }

    public NormalizedLog(
            UUID processingRecordId,
            UUID rawLogId,
            UUID organizationId,
            UUID applicationId,
            String applicationName,
            String originalLevel,
            LogLevel normalizedLevel,
            Instant originalTimestampUtc,
            Instant normalizedTimestampUtc,
            String serviceName,
            String normalizedServiceName,
            EnvironmentType environment,
            String loggerName,
            String normalizedLoggerName,
            String traceId,
            String spanId,
            String message,
            Map<String, Object> enrichedMetadata,
            String ingestionSource,
            Instant processedAt
    ) {
        this.processingRecordId = processingRecordId;
        this.rawLogId = rawLogId;
        this.organizationId = organizationId;
        this.applicationId = applicationId;
        this.applicationName = applicationName;
        this.originalLevel = originalLevel;
        this.normalizedLevel = normalizedLevel;
        this.originalTimestampUtc = originalTimestampUtc;
        this.normalizedTimestampUtc = normalizedTimestampUtc;
        this.serviceName = serviceName;
        this.normalizedServiceName = normalizedServiceName;
        this.environment = environment;
        this.loggerName = loggerName;
        this.normalizedLoggerName = normalizedLoggerName;
        this.traceId = traceId;
        this.spanId = spanId;
        this.message = message;
        this.enrichedMetadata = enrichedMetadata;
        this.ingestionSource = ingestionSource;
        this.processedAt = processedAt;
    }

    @PrePersist
    void onCreate() {
        if (this.processedAt == null) {
            this.processedAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getProcessingRecordId() {
        return processingRecordId;
    }

    public UUID getRawLogId() {
        return rawLogId;
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public UUID getApplicationId() {
        return applicationId;
    }

    public String getApplicationName() {
        return applicationName;
    }

    public String getOriginalLevel() {
        return originalLevel;
    }

    public LogLevel getNormalizedLevel() {
        return normalizedLevel;
    }

    public Instant getOriginalTimestampUtc() {
        return originalTimestampUtc;
    }

    public Instant getNormalizedTimestampUtc() {
        return normalizedTimestampUtc;
    }

    public String getServiceName() {
        return serviceName;
    }

    public String getNormalizedServiceName() {
        return normalizedServiceName;
    }

    public EnvironmentType getEnvironment() {
        return environment;
    }

    public String getLoggerName() {
        return loggerName;
    }

    public String getNormalizedLoggerName() {
        return normalizedLoggerName;
    }

    public String getTraceId() {
        return traceId;
    }

    public String getSpanId() {
        return spanId;
    }

    public String getMessage() {
        return message;
    }

    public Map<String, Object> getEnrichedMetadata() {
        return enrichedMetadata;
    }

    public String getIngestionSource() {
        return ingestionSource;
    }

    public Instant getProcessedAt() {
        return processedAt;
    }
}
