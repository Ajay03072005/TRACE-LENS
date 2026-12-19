package com.tracelens.request.ingestion;

import com.tracelens.entity.application.EnvironmentType;
import com.tracelens.entity.telemetry.LogLevel;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record LogEventRequest(
        @NotNull(message = "timestamp is required")
        Instant timestamp,

        @NotNull(message = "level is required")
        LogLevel level,

        @NotBlank(message = "message is required")
        @Size(max = 16384, message = "message must not exceed 16384 characters")
        String message,

        @NotBlank(message = "loggerName is required")
        @Size(max = 255, message = "loggerName must not exceed 255 characters")
        String loggerName,

        @NotBlank(message = "serviceName is required")
        @Size(max = 120, message = "serviceName must not exceed 120 characters")
        String serviceName,

        @NotNull(message = "environment is required")
        EnvironmentType environment,

        @NotNull(message = "applicationId is required")
        UUID applicationId,

        @Pattern(regexp = "^$|^[A-Za-z0-9_-]{1,64}$", message = "traceId contains invalid characters or exceeds 64 chars")
        String traceId,

        @Pattern(regexp = "^$|^[A-Za-z0-9_-]{1,64}$", message = "spanId contains invalid characters or exceeds 64 chars")
        String spanId,

        Map<String, Object> metadata
) {
}
