package com.tracelens.entity.telemetry;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Distributed trace header aggregating timing and status bounds across its ingested spans.
 */
@Entity
@Table(name = "telemetry_traces")
public class TelemetryTrace {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "application_id", nullable = false)
    private UUID applicationId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "trace_id", nullable = false, length = 64)
    private String traceId;

    @Column(name = "service_name", nullable = false, length = 120)
    private String serviceName;

    @Column(name = "root_operation", length = 255)
    private String rootOperation;

    @Column(name = "start_time", nullable = false)
    private Instant startTime;

    @Column(name = "end_time", nullable = false)
    private Instant endTime;

    @Column(name = "duration_ms", nullable = false)
    private long durationMs;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private SpanStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected TelemetryTrace() {
    }

    public TelemetryTrace(
            UUID applicationId,
            UUID organizationId,
            String traceId,
            String serviceName,
            String rootOperation,
            Instant startTime,
            Instant endTime,
            long durationMs,
            SpanStatus status
    ) {
        this.applicationId = applicationId;
        this.organizationId = organizationId;
        this.traceId = traceId;
        this.serviceName = serviceName;
        this.rootOperation = rootOperation;
        this.startTime = startTime;
        this.endTime = endTime;
        this.durationMs = durationMs;
        this.status = status;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public void absorbSpan(
            Instant spanStart,
            Instant spanEnd,
            long spanDurationMs,
            SpanStatus spanStatus,
            String operationName,
            boolean isRootSpan
    ) {
        if (spanStart.isBefore(this.startTime)) {
            this.startTime = spanStart;
        }
        if (spanEnd.isAfter(this.endTime)) {
            this.endTime = spanEnd;
        }
        long boundsMs = Math.max(0L, Duration.between(this.startTime, this.endTime).toMillis());
        this.durationMs = Math.max(boundsMs, Math.max(this.durationMs, spanDurationMs));
        if (spanStatus == SpanStatus.ERROR) {
            this.status = SpanStatus.ERROR;
        } else if (this.status == SpanStatus.UNSET && spanStatus == SpanStatus.OK) {
            this.status = SpanStatus.OK;
        }
        if (isRootSpan && operationName != null && !operationName.isBlank()) {
            this.rootOperation = operationName;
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

    public String getTraceId() {
        return traceId;
    }

    public String getServiceName() {
        return serviceName;
    }

    public String getRootOperation() {
        return rootOperation;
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
}
