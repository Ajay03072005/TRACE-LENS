package com.tracelens.entity.processing;

/**
 * Lifecycle states tracked for every raw telemetry item processed by Phase 4.
 */
public enum ProcessingStatus {
    RECEIVED,
    PENDING,
    PROCESSING,
    PROCESSED,
    FAILED,
    REJECTED,
    SKIPPED
}
