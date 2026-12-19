package com.tracelens.request.ingestion;

import com.tracelens.entity.telemetry.SpanStatus;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record TraceSpanEventRequest(
        @NotBlank(message = "traceId is required")
        @Pattern(regexp = "^[A-Za-z0-9_-]{1,64}$", message = "traceId must be 1-64 alphanumeric, dash, or underscore chars")
        String traceId,

        @NotBlank(message = "spanId is required")
        @Pattern(regexp = "^[A-Za-z0-9_-]{1,64}$", message = "spanId must be 1-64 alphanumeric, dash, or underscore chars")
        String spanId,

        @Pattern(regexp = "^$|^[A-Za-z0-9_-]{1,64}$", message = "parentSpanId must be 1-64 alphanumeric, dash, or underscore chars")
        String parentSpanId,

        @NotBlank(message = "operationName is required")
        @Size(max = 255, message = "operationName must not exceed 255 characters")
        String operationName,

        @NotBlank(message = "serviceName is required")
        @Size(max = 120, message = "serviceName must not exceed 120 characters")
        String serviceName,

        @NotNull(message = "startTime is required")
        Instant startTime,

        @NotNull(message = "endTime is required")
        Instant endTime,

        @NotNull(message = "duration is required")
        @Min(value = 0, message = "duration must be non-negative")
        Long duration,

        @NotNull(message = "status is required")
        SpanStatus status,

        Map<String, Object> attributes,

        @NotNull(message = "applicationId is required")
        UUID applicationId
) {
}
