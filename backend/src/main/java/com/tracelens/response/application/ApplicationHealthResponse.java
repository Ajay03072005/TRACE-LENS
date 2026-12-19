package com.tracelens.response.application;

import com.tracelens.entity.application.ApplicationConnectionState;
import com.tracelens.entity.application.ApplicationStatus;

import java.time.Instant;
import java.util.UUID;

public record ApplicationHealthResponse(
        UUID applicationId,
        ApplicationStatus applicationStatus,
        ApplicationConnectionState connectionStatus,
        String statusReason,
        int activeApiKeyCount,
        int configuredIntegrationCount,
        int connectedIntegrationCount,
        int errorIntegrationCount,
        Instant lastSuccessfulIngestionAt,
        Instant lastConnectionActivityAt,
        Instant evaluatedAt
) {
}
