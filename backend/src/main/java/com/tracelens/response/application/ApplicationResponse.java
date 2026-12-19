package com.tracelens.response.application;

import com.tracelens.entity.application.Application;
import com.tracelens.entity.application.ApplicationConnectionState;
import com.tracelens.entity.application.ApplicationStatus;
import com.tracelens.entity.application.ApplicationType;
import com.tracelens.entity.application.EnvironmentType;

import java.time.Instant;
import java.util.UUID;

public record ApplicationResponse(
        UUID id,
        UUID organizationId,
        String name,
        String description,
        ApplicationType applicationType,
        String technologyStack,
        String applicationUrl,
        EnvironmentType environment,
        ApplicationStatus status,
        ApplicationConnectionState connectionStatus,
        int activeApiKeyCount,
        int integrationCount,
        Instant lastIngestedAt,
        Instant createdAt,
        Instant updatedAt
) {

    public static ApplicationResponse from(
            Application application,
            ApplicationConnectionState connectionStatus,
            int activeApiKeyCount,
            int integrationCount
    ) {
        return new ApplicationResponse(
                application.getId(),
                application.getOrganization().getId(),
                application.getName(),
                application.getDescription(),
                application.getApplicationType(),
                application.getTechnologyStack(),
                application.getApplicationUrl(),
                application.getEnvironment(),
                application.getStatus(),
                connectionStatus,
                activeApiKeyCount,
                integrationCount,
                application.getLastIngestedAt(),
                application.getCreatedAt(),
                application.getUpdatedAt()
        );
    }
}
