package com.tracelens.response.processing;

import com.tracelens.entity.processing.ProcessingStatus;
import com.tracelens.entity.processing.TelemetryProcessingRecord;
import com.tracelens.entity.processing.TelemetryType;

import java.time.Instant;
import java.util.UUID;

/**
 * Diagnostic view for FAILED, REJECTED, or SKIPPED processing records without exposing stack traces.
 */
public record ProcessingErrorResponse(
        UUID processingRecordId,
        UUID organizationId,
        UUID applicationId,
        TelemetryType telemetryType,
        UUID sourceRecordId,
        ProcessingStatus status,
        String errorReason,
        int retryCount,
        Instant startedAt,
        Instant completedAt,
        Instant updatedAt
) {
    public static ProcessingErrorResponse from(TelemetryProcessingRecord record) {
        return new ProcessingErrorResponse(
                record.getId(),
                record.getOrganizationId(),
                record.getApplicationId(),
                record.getTelemetryType(),
                record.getSourceRecordId(),
                record.getStatus(),
                record.getErrorReason(),
                record.getRetryCount(),
                record.getStartedAt(),
                record.getCompletedAt(),
                record.getUpdatedAt()
        );
    }
}
