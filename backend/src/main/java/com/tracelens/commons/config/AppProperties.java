package com.tracelens.commons.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * Typed application configuration bound from the {@code tracelens} namespace.
 */
@ConfigurationProperties(prefix = "tracelens")
public record AppProperties(
        Cors cors,
        Pagination pagination,
        Security security,
        Ingestion ingestion
) {

    public record Cors(
            List<String> allowedOrigins,
            List<String> allowedMethods,
            List<String> allowedHeaders,
            boolean allowCredentials,
            long maxAgeSeconds
    ) {
    }

    public record Pagination(
            int defaultPageSize,
            int maxPageSize
    ) {
    }

    public record Security(
            Jwt jwt,
            Cookie cookie,
            RateLimit rateLimit,
            PasswordReset passwordReset,
            Integration integration
    ) {
        public record Jwt(
                String secret,
                String issuer,
                long accessExpirationMs,
                long refreshExpirationMs
        ) {
        }

        public record Cookie(
                String refreshCookieName,
                boolean secure,
                String sameSite
        ) {
        }

        public record RateLimit(
                int maxAttempts,
                long windowSeconds
        ) {
        }

        public record PasswordReset(
                long expirationMinutes
        ) {
        }

        public record Integration(
                String encryptionKey
        ) {
        }
    }

    public record Ingestion(
            int maxBatchSize,
            int maxPayloadBytes,
            int rateLimitMaxRequests,
            long rateLimitWindowSeconds
    ) {
    }
}
