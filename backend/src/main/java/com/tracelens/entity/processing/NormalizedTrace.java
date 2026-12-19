package com.tracelens.entity.processing;

import com.tracelens.entity.application.EnvironmentType;
import com.tracelens.entity.telemetry.SpanStatus;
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
 * Normalized distributed trace span preserving original span timing, status, and attributes.
 */
@Entity
@Table(name = "normalized_traces")
public class NormalizedTrace {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "processing_record_id", nullable = false, unique = true)
    private UUID processingRecordId;

    @Column(name = "raw_trace_id", nullable = false)
    private UUID rawTraceId;

    @Column(name = "raw_span_id", nullable = false, unique = true)
    private UUID rawSpanId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "application_id", nullable = false)
    private UUID applicationId;

    @Column(name = "application_name", nullable = false, length = 120)
    private String applicationName;

    @Column(name = "trace_id", nullable = false, length = 64)
    private String traceId;

    @Column(name = "span_id", nullable = false, length = 64)
    private String spanId;

    @Column(name = "parent_span_id", length = 64)
    private String parentSpanId;

    @Column(name = "original_operation_name", nullable = false, length = 255)
    private String originalOperationName;

    @Column(name = "normalized_operation_name", nullable = false, length = 255)
    private String normalizedOperationName;

    @Column(name = "service_name", nullable = false, length = 120)
    private String serviceName;

    @Column(name = "normalized_service_name", nullable = false, length = 120)
    private String normalizedServiceName;

    @Enumerated(EnumType.STRING)
    @Column(name = "environment", nullable = false, length = 32)
    private EnvironmentType environment;

    @Column(name = "start_time_utc", nullable = false)
    private Instant startTimeUtc;

    @Column(name = "end_time_utc", nullable = false)
    private Instant endTimeUtc;

    @Column(name = "original_duration_ms", nullable = false)
    private long originalDurationMs;

    @Column(name = "normalized_duration_ms", nullable = false)
    private long normalizedDurationMs;

    @Column(name = "original_status", nullable = false, length = 32)
    private String originalStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "normalized_status", nullable = false, length = 16)
    private SpanStatus normalizedStatus;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "enriched_attributes", columnDefinition = "jsonb")
    private Map<String, Object> enrichedAttributes;

    @Column(name = "ingestion_source", nullable = false, length = 64)
    private String ingestionSource;

    @Column(name = "processed_at", nullable = false, updatable = false)
    private Instant processedAt;

    protected NormalizedTrace() {
    }

    public NormalizedTrace(
            UUID processingRecordId,
            UUID rawTraceId,
            UUID rawSpanId,
            UUID organizationId,
            UUID applicationId,
            String applicationName,
            String traceId,
            String spanId,
            String parentSpanId,
            String originalOperationName,
            String normalizedOperationName,
            String serviceName,
            String normalizedServiceName,
            EnvironmentType environment,
            Instant startTimeUtc,
            Instant endTimeUtc,
            long originalDurationMs,
            long normalizedDurationMs,
            String originalStatus,
            SpanStatus normalizedStatus,
            Map<String, Object> enrichedAttributes,
            String ingestionSource,
            Instant processedAt
    ) {
        this.processingRecordId = processingRecordId;
        this.rawTraceId = rawTraceId;
        this.rawSpanId = rawSpanId;
        this.organizationId = organizationId;
        this.applicationId = applicationId;
        this.applicationName = applicationName;
        this.traceId = traceId;
        this.spanId = spanId;
        this.parentSpanId = parentSpanId;
        this.originalOperationName = originalOperationName;
        this.normalizedOperationName = normalizedOperationName;
        this.serviceName = serviceName;
        this.normalizedServiceName = normalizedServiceName;
        this.environment = environment;
        this.startTimeUtc = startTimeUtc;
        this.endTimeUtc = endTimeUtc;
        this.originalDurationMs = originalDurationMs;
        this.normalizedDurationMs = normalizedDurationMs;
        this.originalStatus = originalStatus;
        this.normalizedStatus = normalizedStatus;
        this.enrichedAttributes = enrichedAttributes;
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

    public UUID getRawTraceId() {
        return rawTraceId;
    }

    public UUID getRawSpanId() {
        return rawSpanId;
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

    public String getTraceId() {
        return traceId;
    }

    public String getSpanId() {
        return spanId;
    }

    public String getParentSpanId() {
        return parentSpanId;
    }

    public String getOriginalOperationName() {
        return originalOperationName;
    }

    public String getNormalizedOperationName() {
        return normalizedOperationName;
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

    public Instant getStartTimeUtc() {
        return startTimeUtc;
    }

    public Instant getEndTimeUtc() {
        return endTimeUtc;
    }

    public long getOriginalDurationMs() {
        return originalDurationMs;
    }

    public long getNormalizedDurationMs() {
        return normalizedDurationMs;
    }

    public String getOriginalStatus() {
        return originalStatus;
    }

    public SpanStatus getNormalizedStatus() {
        return normalizedStatus;
    }

    public Map<String, Object> getEnrichedAttributes() {
        return enrichedAttributes;
    }

    public String getIngestionSource() {
        return ingestionSource;
    }

    public Instant getProcessedAt() {
        return processedAt;
    }
}
