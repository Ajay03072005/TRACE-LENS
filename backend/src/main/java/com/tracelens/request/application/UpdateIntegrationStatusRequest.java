package com.tracelens.request.application;

import com.tracelens.entity.application.IntegrationStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateIntegrationStatusRequest(
        @NotNull(message = "Integration status is required")
        IntegrationStatus status
) {
}
