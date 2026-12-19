package com.tracelens.response.processing;

import com.tracelens.entity.processing.ProcessingStatus;
import com.tracelens.entity.processing.TelemetryType;

import java.util.Map;
import java.util.UUID;

/**
 * Aggregated processing status and telemetry category counts scoped to an organization or application.
 */
public record ProcessingSummaryResponse(
        UUID organizationId,
        UUID applicationId,
        long totalRecords,
        Map<ProcessingStatus, Long> statusCounts,
        Map<TelemetryType, Long> telemetryTypeCounts,
        Double averageProcessingDurationMs
) {
}
