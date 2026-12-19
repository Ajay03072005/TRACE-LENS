package com.tracelens.request.ingestion;

import com.tracelens.entity.application.EnvironmentType;
import com.tracelens.entity.telemetry.MetricType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record MetricEventRequest(
        @NotBlank(message = "metricName is required")
        @Pattern(
                regexp = "^[A-Za-z][A-Za-z0-9_.:/-]{0,159}$",
                message = "metricName must start with a letter and contain only valid metric characters"
        )
        String metricName,

        @NotNull(message = "metricType is required")
        MetricType metricType,

        @NotNull(message = "value is required")
        Double value,

        @NotNull(message = "timestamp is required")
        Instant timestamp,

        @Size(max = 40, message = "unit must not exceed 40 characters")
        String unit,

        @NotBlank(message = "serviceName is required")
        @Size(max = 120, message = "serviceName must not exceed 120 characters")
        String serviceName,

        @NotNull(message = "environment is required")
        EnvironmentType environment,

        @NotNull(message = "applicationId is required")
        UUID applicationId,

        Map<String, Object> labels
) {
}
