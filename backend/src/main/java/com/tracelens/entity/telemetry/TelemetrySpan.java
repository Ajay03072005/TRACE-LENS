package com.tracelens.entity.telemetry;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Individual distributed trace span uniquely identified within an application by (traceId, spanId).
 */
@Entity
@Table(name = "telemetry_spans")
public class TelemetrySpan {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trace_record_id", nullable = false)
    private TelemetryTrace trace;

    @Column(name = "application_id", nullable = false)
    private UUID applicationId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "trace_id", nullable = false, length = 64)
    private String traceId;

    @Column(name = "span_id", nullable = false, length = 64)
    private String spanId;

    @Column(name = "parent_span_id", length = 64)
    private String parentSpanId;

    @Column(name = "operation_name", nullable = false, length = 255)
    private String operationName;

    @Column(name = "service_name", nullable = false, length = 120)
    private String serviceName;

    @Column(name = "start_time", nullable = false)
    private Instant startTime;

    @Column(name = "end_time", nullable = false)
    private Instant endTime;

    @Column(name = "duration_ms", nullable = false)
    private long durationMs;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private SpanStatus status;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "attributes", columnDefinition = "jsonb")
    private Map<String, Object> attributes;

    @Column(name = "ingested_at", nullable = false, updatable = false)
    private Instant ingestedAt;

    protected TelemetrySpan() {
    }

    public TelemetrySpan(
            TelemetryTrace trace,
            UUID applicationId,
            UUID organizationId,
            String traceId,
            String spanId,
            String parentSpanId,
            String operationName,
            String serviceName,
            Instant startTime,
            Instant endTime,
            long durationMs,
            SpanStatus status,
            Map<String, Object> attributes
    ) {
        this.trace = trace;
        this.applicationId = applicationId;
        this.organizationId = organizationId;
        this.traceId = traceId;
        this.spanId = spanId;
        this.parentSpanId = parentSpanId;
        this.operationName = operationName;
        this.serviceName = serviceName;
        this.startTime = startTime;
        this.endTime = endTime;
        this.durationMs = durationMs;
        this.status = status;
        this.attributes = attributes;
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

    public TelemetryTrace getTrace() {
        return trace;
    }

    public UUID getApplicationId() {
        return applicationId;
    }

    public UUID getOrganizationId() {
        return organizationId;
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

    public String getOperationName() {
        return operationName;
    }

    public String getServiceName() {
        return serviceName;
    }

    public Instant getStartTime() {
        return startTime;
    }

    public Instant getEndTime() {
        return endTime;
    }

    public long getDurationMs() {
        return durationMs;
    }

    public SpanStatus getStatus() {
        return status;
    }

    public Map<String, Object> getAttributes() {
        return attributes;
    }

    public Instant getIngestedAt() {
        return ingestedAt;
    }
}
