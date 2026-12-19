package com.tracelens.response.application;

import com.tracelens.entity.application.ApiKeyStatus;
import com.tracelens.entity.application.ApplicationApiKey;

import java.time.Instant;
import java.util.UUID;

/**
 * One-time response returned exclusively when generating or rotating an API key.
 */
public record ApplicationApiKeyCreatedResponse(
        UUID id,
        UUID applicationId,
        UUID organizationId,
        String keyName,
        String keyPrefix,
        String maskedKey,
        String apiKey,
        ApiKeyStatus status,
        Instant expiresAt,
        Instant createdAt
) {

    public static ApplicationApiKeyCreatedResponse from(
            ApplicationApiKey key,
            String plaintextApiKey
    ) {
        return new ApplicationApiKeyCreatedResponse(
                key.getId(),
                key.getApplication().getId(),
                key.getOrganization().getId(),
                key.getKeyName(),
                key.getKeyPrefix(),
                key.getKeyPrefix() + "••••••••••••••••",
                plaintextApiKey,
                key.getKeyStatus(),
                key.getExpiresAt(),
                key.getCreatedAt()
        );
    }
}
