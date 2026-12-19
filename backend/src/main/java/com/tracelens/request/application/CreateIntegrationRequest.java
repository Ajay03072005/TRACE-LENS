package com.tracelens.request.application;

import com.tracelens.entity.application.IntegrationType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Map;

public record CreateIntegrationRequest(
        @NotBlank(message = "Integration name is required")
        @Size(min = 2, max = 120, message = "Integration name must be between 2 and 120 characters")
        String integrationName,

        @NotNull(message = "Integration type is required")
        IntegrationType integrationType,

        @NotNull(message = "Integration configuration is required")
        Map<String, Object> configuration
) {
}
