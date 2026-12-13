package com.tracelens.service.auth;

import com.tracelens.commons.config.AppProperties;
import com.tracelens.commons.exception.RateLimitExceededException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory fixed-window rate limiter protecting login endpoints from brute-force attempts.
 */
@Service
public class LoginRateLimiterService {

    private final int maxAttempts;
    private final long windowSeconds;
    private final Map<String, AttemptWindow> attempts = new ConcurrentHashMap<>();

    public LoginRateLimiterService(AppProperties appProperties) {
        AppProperties.Security.RateLimit config = appProperties.security().rateLimit();
        this.maxAttempts = config.maxAttempts();
        this.windowSeconds = config.windowSeconds();
    }

    public void checkAllowed(String key) {
        Instant now = Instant.now();
        AttemptWindow window = attempts.get(key);
        if (window == null) {
            return;
        }
        synchronized (window) {
            if (now.isAfter(window.windowStart.plusSeconds(windowSeconds))) {
                attempts.remove(key, window);
                return;
            }
            if (window.count >= maxAttempts) {
                throw new RateLimitExceededException("Too many failed login attempts. Please try again later.");
            }
        }
    }

    public void recordFailure(String key) {
        Instant now = Instant.now();
        attempts.compute(key, (k, existing) -> {
            if (existing == null || now.isAfter(existing.windowStart.plusSeconds(windowSeconds))) {
                return new AttemptWindow(now, 1);
            }
            synchronized (existing) {
                existing.count++;
                return existing;
            }
        });
        cleanupExpired(now);
    }

    public void reset(String key) {
        attempts.remove(key);
    }

    private void cleanupExpired(Instant now) {
        if (attempts.size() > 1000) {
            attempts.entrySet().removeIf(entry -> now.isAfter(entry.getValue().windowStart.plusSeconds(windowSeconds)));
        }
    }

    private static final class AttemptWindow {
        private final Instant windowStart;
        private int count;

        private AttemptWindow(Instant windowStart, int count) {
            this.windowStart = windowStart;
            this.count = count;
        }
    }
}
