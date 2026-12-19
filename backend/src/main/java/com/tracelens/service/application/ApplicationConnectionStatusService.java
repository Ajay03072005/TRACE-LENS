package com.tracelens.service.application;

import com.tracelens.entity.application.ApiKeyStatus;
import com.tracelens.entity.application.Application;
import com.tracelens.entity.application.ApplicationApiKey;
import com.tracelens.entity.application.ApplicationConnectionState;
import com.tracelens.entity.application.ApplicationStatus;
import com.tracelens.entity.application.Integration;
import com.tracelens.entity.application.IntegrationStatus;
import com.tracelens.response.application.ApplicationHealthResponse;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Computes an application's real connection state from application status, API keys,
 * integration health, and recorded ingestion activity.
 */
@Service
public class ApplicationConnectionStatusService {

    public ApplicationHealthResponse evaluate(
            Application application,
            List<ApplicationApiKey> apiKeys,
            List<Integration> integrations
    ) {
        Instant now = Instant.now();

        int activeApiKeys = (int) apiKeys.stream()
                .filter(key -> key.resolveEffectiveStatus(now) == ApiKeyStatus.ACTIVE)
                .count();

        int configuredIntegrations = (int) integrations.stream()
                .filter(i -> i.getStatus() != IntegrationStatus.DISABLED)
                .count();

        int connectedIntegrations = (int) integrations.stream()
                .filter(i -> i.getStatus() == IntegrationStatus.CONNECTED)
                .count();

        int errorIntegrations = (int) integrations.stream()
                .filter(i -> i.getStatus() == IntegrationStatus.ERROR)
                .count();

        Instant lastApiKeyUse = apiKeys.stream()
                .map(ApplicationApiKey::getLastUsedAt)
                .filter(Objects::nonNull)
                .max(Comparator.naturalOrder())
                .orElse(null);

        Instant lastIntegrationConnect = integrations.stream()
                .map(Integration::getLastConnectedAt)
                .filter(Objects::nonNull)
                .max(Comparator.naturalOrder())
                .orElse(null);

        Instant lastConnectionActivity = latestOf(
                application.getLastIngestedAt(),
                lastApiKeyUse,
                lastIntegrationConnect
        );

        StatusDecision decision = decideState(
                application,
                activeApiKeys,
                configuredIntegrations,
                connectedIntegrations,
                errorIntegrations
        );

        return new ApplicationHealthResponse(
                application.getId(),
                application.getStatus(),
                decision.state(),
                decision.reason(),
                activeApiKeys,
                configuredIntegrations,
                connectedIntegrations,
                errorIntegrations,
                application.getLastIngestedAt(),
                lastConnectionActivity,
                now
        );
    }

    private StatusDecision decideState(
            Application application,
            int activeApiKeys,
            int configuredIntegrations,
            int connectedIntegrations,
            int errorIntegrations
    ) {
        if (application.getStatus() != ApplicationStatus.ACTIVE) {
            return new StatusDecision(
                    ApplicationConnectionState.INACTIVE,
                    "Application status is " + application.getStatus()
            );
        }
        if (errorIntegrations > 0) {
            return new StatusDecision(
                    ApplicationConnectionState.CONNECTION_ERROR,
                    errorIntegrations + " integration(s) reported a connection error"
            );
        }
        if (activeApiKeys == 0 && configuredIntegrations == 0) {
            return new StatusDecision(
                    ApplicationConnectionState.CONFIGURATION_REQUIRED,
                    "Generate an active API key or configure an integration"
            );
        }
        if (application.getLastIngestedAt() != null || connectedIntegrations > 0) {
            return new StatusDecision(
                    ApplicationConnectionState.CONNECTED,
                    "Active telemetry connection verified"
            );
        }
        return new StatusDecision(
                ApplicationConnectionState.NOT_CONNECTED,
                "Configured and awaiting first authenticated telemetry event"
        );
    }

    private Instant latestOf(Instant... instants) {
        Instant latest = null;
        for (Instant candidate : instants) {
            if (candidate != null && (latest == null || candidate.isAfter(latest))) {
                latest = candidate;
            }
        }
        return latest;
    }

    private record StatusDecision(ApplicationConnectionState state, String reason) {
    }
}
