package com.tracelens.service.ingestion;

import com.tracelens.commons.config.AppProperties;
import com.tracelens.commons.exception.RateLimitExceededException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-API-key fixed-window rate limiter protecting telemetry ingestion endpoints from bursts.
 */
@Service
public class IngestionRateLimiterService {

    private final int maxRequests;
    private final long windowSeconds;
    private final Map<UUID, RequestWindow> windows = new ConcurrentHashMap<>();

    public IngestionRateLimiterService(AppProperties appProperties) {
        AppProperties.Ingestion config = appProperties.ingestion();
        this.maxRequests = config.rateLimitMaxRequests();
        this.windowSeconds = config.rateLimitWindowSeconds();
    }

    public void checkAndConsume(UUID apiKeyId) {
        Instant now = Instant.now();
        RequestWindow window = windows.compute(apiKeyId, (id, existing) -> {
            if (existing == null || now.isAfter(existing.windowStart.plusSeconds(windowSeconds))) {
                return new RequestWindow(now, 1);
            }
            synchronized (existing) {
                existing.count++;
                return existing;
            }
        });

        synchronized (window) {
            if (window.count > maxRequests) {
                throw new RateLimitExceededException("Ingestion rate limit exceeded. Please retry shortly.");
            }
        }

        if (windows.size() > 2000) {
            windows.entrySet().removeIf(entry -> now.isAfter(entry.getValue().windowStart.plusSeconds(windowSeconds)));
        }
    }

    private static final class RequestWindow {
        private final Instant windowStart;
        private int count;

        private RequestWindow(Instant windowStart, int count) {
            this.windowStart = windowStart;
            this.count = count;
        }
    }
}
