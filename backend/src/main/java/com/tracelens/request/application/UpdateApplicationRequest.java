package com.tracelens.request.application;

import com.tracelens.entity.application.ApplicationType;
import com.tracelens.entity.application.EnvironmentType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateApplicationRequest(
        @NotBlank(message = "Application name is required")
        @Size(min = 2, max = 120, message = "Application name must be between 2 and 120 characters")
        String name,

        @Size(max = 1000, message = "Description must not exceed 1000 characters")
        String description,

        @NotNull(message = "Application type is required")
        ApplicationType applicationType,

        @NotBlank(message = "Technology stack is required")
        @Size(min = 2, max = 160, message = "Technology stack must be between 2 and 160 characters")
        String technologyStack,

        @Size(max = 500, message = "Application URL must not exceed 500 characters")
        @Pattern(
                regexp = "^$|^(https?://).+$",
                message = "Application URL must start with http:// or https://"
        )
        String applicationUrl,

        @NotNull(message = "Environment is required")
        EnvironmentType environment
) {
}
