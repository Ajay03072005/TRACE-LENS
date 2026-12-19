package com.tracelens.service.processing;

/**
 * Signals deterministic validation or normalization rejection for an untrusted telemetry record
 * so it can be recorded with {@code REJECTED} status without discarding raw telemetry.
 */
public class TelemetryRejectionException extends RuntimeException {

    public TelemetryRejectionException(String message) {
        super(message);
    }
}
