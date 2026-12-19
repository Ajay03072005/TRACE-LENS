package com.tracelens.service.processing;

import com.tracelens.entity.application.Application;
import com.tracelens.entity.application.ApplicationType;
import com.tracelens.entity.application.EnvironmentType;
import com.tracelens.repository.application.ApplicationRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Enriches validated telemetry with authoritative application and organization metadata from PostgreSQL.
 */
@Service
public class TelemetryEnrichmentService {

    public static final String DEFAULT_INGESTION_SOURCE = "REST_API";
    private static final int MAX_USER_ENTRIES = 64;

    private final ApplicationRepository applicationRepository;

    public TelemetryEnrichmentService(ApplicationRepository applicationRepository) {
        this.applicationRepository = applicationRepository;
    }

    public EnrichedApplicationContext resolveAndValidateOwnership(
            UUID organizationId,
            UUID applicationId,
            String ingestionSource
    ) {
        if (organizationId == null || applicationId == null) {
            throw new TelemetryRejectionException("Telemetry record is missing organization or application ownership");
        }

        Application application = applicationRepository.findByIdAndOrganizationId(applicationId, organizationId)
                .orElseThrow(() -> new TelemetryRejectionException(
                        "Application does not exist or does not belong to telemetry organization"));

        String resolvedSource = ingestionSource == null || ingestionSource.isBlank()
                ? DEFAULT_INGESTION_SOURCE
                : ingestionSource.trim();

        return new EnrichedApplicationContext(
                application.getOrganization().getId(),
                application.getId(),
                application.getName(),
                application.getEnvironment(),
                application.getApplicationType(),
                application.getTechnologyStack(),
                resolvedSource
        );
    }

    /**
     * Produces a safe defensive copy of untrusted map fields enriched with authoritative TraceLens context.
     */
    public Map<String, Object> enrichTelemetryMap(
            Map<String, Object> rawAttributes,
            EnrichedApplicationContext context,
            Instant processedAt
    ) {
        Map<String, Object> enriched = new LinkedHashMap<>();
        if (rawAttributes != null && !rawAttributes.isEmpty()) {
            int count = 0;
            for (Map.Entry<String, Object> entry : rawAttributes.entrySet()) {
                if (count >= MAX_USER_ENTRIES) {
                    break;
                }
                String key = entry.getKey();
                if (key == null || key.isBlank() || "tracelens".equals(key)) {
                    continue;
                }
                enriched.put(key.trim(), sanitizeUntrustedValue(entry.getValue()));
                count++;
            }
        }

        Map<String, Object> tracelensMeta = new LinkedHashMap<>();
        tracelensMeta.put("applicationId", context.applicationId().toString());
        tracelensMeta.put("applicationName", context.applicationName());
        tracelensMeta.put("organizationId", context.organizationId().toString());
        tracelensMeta.put("environment", context.environment().name());
        tracelensMeta.put("applicationType", context.applicationType().name());
        tracelensMeta.put("technologyStack", context.technologyStack());
        tracelensMeta.put("ingestionSource", context.ingestionSource());
        tracelensMeta.put("processedAt", processedAt.toString());

        enriched.put("tracelens", tracelensMeta);
        return enriched;
    }

    private static Object sanitizeUntrustedValue(Object value) {
        if (value instanceof String s) {
            return s.length() <= 2048 ? s : s.substring(0, 2048);
        }
        return value;
    }

    public record EnrichedApplicationContext(
            UUID organizationId,
            UUID applicationId,
            String applicationName,
            EnvironmentType environment,
            ApplicationType applicationType,
            String technologyStack,
            String ingestionSource
    ) {
    }
}
