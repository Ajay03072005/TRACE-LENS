package com.tracelens.response.processing;

import com.tracelens.entity.processing.ProcessingStatus;
import com.tracelens.entity.processing.TelemetryProcessingRecord;
import com.tracelens.entity.processing.TelemetryType;

import java.time.Instant;
import java.util.UUID;

/**
 * Summary of a telemetry processing lifecycle record.
 */
public record ProcessingRecordResponse(
        UUID id,
        UUID organizationId,
        UUID applicationId,
        TelemetryType telemetryType,
        UUID sourceRecordId,
        String fingerprintHash,
        ProcessingStatus status,
        String errorReason,
        int retryCount,
        Instant startedAt,
        Instant completedAt,
        Long processingDurationMs,
        Instant createdAt,
        Instant updatedAt
) {
    public static ProcessingRecordResponse from(TelemetryProcessingRecord record) {
        return new ProcessingRecordResponse(
                record.getId(),
                record.getOrganizationId(),
                record.getApplicationId(),
                record.getTelemetryType(),
                record.getSourceRecordId(),
                record.getFingerprintHash(),
                record.getStatus(),
                record.getErrorReason(),
                record.getRetryCount(),
                record.getStartedAt(),
                record.getCompletedAt(),
                record.getProcessingDurationMs(),
                record.getCreatedAt(),
                record.getUpdatedAt()
        );
    }
}
