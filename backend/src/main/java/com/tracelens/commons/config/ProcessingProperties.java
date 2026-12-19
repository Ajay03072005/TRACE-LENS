package com.tracelens.commons.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Typed configuration properties for Phase 4 telemetry processing and normalization.
 */
@ConfigurationProperties(prefix = "tracelens.processing")
public record ProcessingProperties(
        int batchSize,
        long deduplicationWindowSeconds,
        int maxRetries,
        long maxFutureSkewSeconds,
        long maxSpanDurationDriftMs,
        int corePoolSize,
        int maxPoolSize,
        int queueCapacity,
        int awaitTerminationSeconds,
        long pollIntervalMs,
        boolean asyncEnabled,
        boolean schedulerEnabled
) {
    public ProcessingProperties {
        batchSize = batchSize > 0 ? batchSize : 100;
        deduplicationWindowSeconds = deduplicationWindowSeconds >= 0 ? deduplicationWindowSeconds : 300L;
        maxRetries = maxRetries >= 0 ? maxRetries : 3;
        maxFutureSkewSeconds = maxFutureSkewSeconds > 0 ? maxFutureSkewSeconds : 300L;
        maxSpanDurationDriftMs = maxSpanDurationDriftMs >= 0 ? maxSpanDurationDriftMs : 5000L;
        corePoolSize = corePoolSize > 0 ? corePoolSize : 2;
        maxPoolSize = maxPoolSize >= corePoolSize ? maxPoolSize : Math.max(corePoolSize, 4);
        queueCapacity = queueCapacity > 0 ? queueCapacity : 200;
        awaitTerminationSeconds = awaitTerminationSeconds > 0 ? awaitTerminationSeconds : 15;
        pollIntervalMs = pollIntervalMs >= 500 ? pollIntervalMs : 5000L;
    }

    public static ProcessingProperties defaults() {
        return new ProcessingProperties(
                100,
                300L,
                3,
                300L,
                5000L,
                2,
                4,
                200,
                15,
                5000L,
                true,
                true
        );
    }
}
