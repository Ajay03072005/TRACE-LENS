package com.tracelens.service.processing;

import java.util.List;
import java.util.UUID;

/**
 * Application event emitted when ingested raw telemetry records are queued for Phase 4 normalization.
 */
public record TelemetryProcessingEvent(List<UUID> processingRecordIds) {
}
