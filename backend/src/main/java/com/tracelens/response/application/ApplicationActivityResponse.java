package com.tracelens.response.application;

import com.tracelens.entity.application.ApplicationConnectionState;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ApplicationActivityResponse(
        UUID applicationId,
        ApplicationConnectionState connectionStatus,
        Instant lastSuccessfulIngestionAt,
        Instant lastApiKeyUsedAt,
        Instant lastIntegrationConnectedAt,
        List<ActivityEvent> recentActivity
) {

    public record ActivityEvent(
            String category,
            String event,
            String detail,
            Instant timestamp
    ) {
    }
}
