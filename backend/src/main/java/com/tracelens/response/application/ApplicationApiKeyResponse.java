package com.tracelens.response.application;

import com.tracelens.entity.application.ApiKeyStatus;
import com.tracelens.entity.application.ApplicationApiKey;

import java.time.Instant;
import java.util.UUID;

/**
 * Safe API key view displaying only the recognizable prefix and masked suffix.
 */
public record ApplicationApiKeyResponse(
        UUID id,
        UUID applicationId,
        UUID organizationId,
        String keyName,
        String keyPrefix,
        String maskedKey,
        ApiKeyStatus status,
        Instant expiresAt,
        Instant lastUsedAt,
        Instant revokedAt,
        Instant createdAt
) {

    public static ApplicationApiKeyResponse from(ApplicationApiKey key, Instant now) {
        return new ApplicationApiKeyResponse(
                key.getId(),
                key.getApplication().getId(),
                key.getOrganization().getId(),
                key.getKeyName(),
                key.getKeyPrefix(),
                key.getKeyPrefix() + "••••••••••••••••",
                key.resolveEffectiveStatus(now),
                key.getExpiresAt(),
                key.getLastUsedAt(),
                key.getRevokedAt(),
                key.getCreatedAt()
        );
    }
}
