package com.tracelens.request.application;

import com.tracelens.entity.application.ApplicationStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateApplicationStatusRequest(
        @NotNull(message = "Application status is required")
        ApplicationStatus status
) {
}
