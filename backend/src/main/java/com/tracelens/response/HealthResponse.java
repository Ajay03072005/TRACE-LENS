package com.tracelens.response;

import java.time.Instant;
import java.util.Map;

/**
 * Health check response DTO describing application and dependency readiness.
 */
public record HealthResponse(
        String status,
        String service,
        Instant timestamp,
        Map<String, DependencyStatus> dependencies
) {

    public record DependencyStatus(String status, String details) {
    }
}
