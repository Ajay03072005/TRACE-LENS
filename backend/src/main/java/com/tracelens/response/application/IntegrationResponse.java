package com.tracelens.response.application;

import com.tracelens.entity.application.Integration;
import com.tracelens.entity.application.IntegrationStatus;
import com.tracelens.entity.application.IntegrationType;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record IntegrationResponse(
        UUID id,
        UUID applicationId,
        UUID organizationId,
        String integrationName,
        IntegrationType integrationType,
        Map<String, Object> configuration,
        IntegrationStatus status,
        Instant lastConnectedAt,
        Instant createdAt,
        Instant updatedAt
) {

    public static IntegrationResponse from(
            Integration integration,
            Map<String, Object> sanitizedConfiguration
    ) {
        return new IntegrationResponse(
                integration.getId(),
                integration.getApplication().getId(),
                integration.getOrganization().getId(),
                integration.getIntegrationName(),
                integration.getIntegrationType(),
                sanitizedConfiguration,
                integration.getStatus(),
                integration.getLastConnectedAt(),
                integration.getCreatedAt(),
                integration.getUpdatedAt()
        );
    }
}
