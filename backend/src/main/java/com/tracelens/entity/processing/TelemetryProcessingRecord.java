package com.tracelens.entity.processing;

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
import jakarta.persistence.Version;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Tracks lifecycle status, retries, deduplication fingerprint, and failure diagnostics
 * for a raw telemetry record.
 */
@Entity
@Table(name = "telemetry_processing_records")
public class TelemetryProcessingRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "application_id", nullable = false)
    private UUID applicationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "telemetry_type", nullable = false, length = 16)
    private TelemetryType telemetryType;

    @Column(name = "source_record_id", nullable = false)
    private UUID sourceRecordId;

    @Column(name = "fingerprint_hash", length = 64)
    private String fingerprintHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ProcessingStatus status;

    @Column(name = "error_reason", length = 1000)
    private String errorReason;

    @Column(name = "retry_count", nullable = false)
    private int retryCount;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "processing_duration_ms")
    private Long processingDurationMs;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected TelemetryProcessingRecord() {
    }

    public TelemetryProcessingRecord(
            UUID organizationId,
            UUID applicationId,
            TelemetryType telemetryType,
            UUID sourceRecordId
    ) {
        this.organizationId = organizationId;
        this.applicationId = applicationId;
        this.telemetryType = telemetryType;
        this.sourceRecordId = sourceRecordId;
        this.status = ProcessingStatus.RECEIVED;
        this.retryCount = 0;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
        if (this.status == null) {
            this.status = ProcessingStatus.RECEIVED;
        }
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public void markPending() {
        this.status = ProcessingStatus.PENDING;
    }

    public void markProcessing(Instant startedAt) {
        this.status = ProcessingStatus.PROCESSING;
        this.startedAt = startedAt;
        this.completedAt = null;
        this.processingDurationMs = null;
    }

    public void markProcessed(String fingerprintHash, Instant completedAt) {
        this.fingerprintHash = fingerprintHash;
        this.status = ProcessingStatus.PROCESSED;
        this.errorReason = null;
        finish(completedAt);
    }

    public void markSkipped(String fingerprintHash, String reason, Instant completedAt) {
        this.fingerprintHash = fingerprintHash;
        this.status = ProcessingStatus.SKIPPED;
        this.errorReason = truncateReason(reason);
        finish(completedAt);
    }

    public void markRejected(String reason, Instant completedAt) {
        this.status = ProcessingStatus.REJECTED;
        this.errorReason = truncateReason(reason);
        finish(completedAt);
    }

    public void markFailed(String reason, Instant completedAt) {
        this.status = ProcessingStatus.FAILED;
        this.retryCount = this.retryCount + 1;
        this.errorReason = truncateReason(reason);
        finish(completedAt);
    }

    private void finish(Instant completedAt) {
        this.completedAt = completedAt;
        if (this.startedAt != null && completedAt != null) {
            this.processingDurationMs = Math.max(0L, Duration.between(this.startedAt, completedAt).toMillis());
        }
    }

    private static String truncateReason(String reason) {
        if (reason == null) {
            return null;
        }
        String trimmed = reason.trim();
        return trimmed.length() <= 1000 ? trimmed : trimmed.substring(0, 1000);
    }

    public UUID getId() {
        return id;
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public UUID getApplicationId() {
        return applicationId;
    }

    public TelemetryType getTelemetryType() {
        return telemetryType;
    }

    public UUID getSourceRecordId() {
        return sourceRecordId;
    }

    public String getFingerprintHash() {
        return fingerprintHash;
    }

    public ProcessingStatus getStatus() {
        return status;
    }

    public String getErrorReason() {
        return errorReason;
    }

    public int getRetryCount() {
        return retryCount;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public Long getProcessingDurationMs() {
        return processingDurationMs;
    }

    public long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
