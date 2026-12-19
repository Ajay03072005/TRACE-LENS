package com.tracelens.security.apikey;

import com.tracelens.entity.application.EnvironmentType;

import java.util.UUID;

/**
 * Resolved application and organization identity context for external API-key authenticated ingestion requests.
 */
public record ApplicationApiKeyContext(
        UUID keyId,
        UUID applicationId,
        UUID organizationId,
        String applicationName,
        EnvironmentType environment,
        String keyPrefix
) {
}
