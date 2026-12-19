package com.tracelens.service.processing;

import com.tracelens.entity.processing.NormalizedLog;
import com.tracelens.entity.processing.TelemetryProcessingRecord;
import com.tracelens.entity.telemetry.LogLevel;
import com.tracelens.entity.telemetry.TelemetryLog;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Locale;
import java.util.Map;

/**
 * Normalizes log severity levels, UTC timestamps, service/logger names, and optional trace links
 * while keeping raw log messages verbatim.
 */
@Service
public class LogNormalizationService {

    private final TelemetryValidationService validationService;
    private final TelemetryEnrichmentService enrichmentService;

    public LogNormalizationService(
            TelemetryValidationService validationService,
            TelemetryEnrichmentService enrichmentService
    ) {
        this.validationService = validationService;
        this.enrichmentService = enrichmentService;
    }

    public NormalizedLog normalize(
            TelemetryProcessingRecord processingRecord,
            TelemetryLog raw,
            TelemetryEnrichmentService.EnrichedApplicationContext context,
            Instant processedAt
    ) {
        validationService.validateLog(raw, processedAt);

        String originalLevel = resolveOriginalLevel(raw);
        LogLevel normalizedLevel = normalizeSeverity(originalLevel);
        Instant originalUtc = raw.getEventTimestamp();
        Instant normalizedUtc = validationService.normalizeToUtc(originalUtc, "eventTimestamp", processedAt);

        String rawService = raw.getServiceName().trim();
        String normalizedService = normalizeServiceName(rawService);
        String rawLogger = raw.getLoggerName().trim();
        String normalizedLogger = normalizeLoggerName(rawLogger);
        String traceId = normalizeOptionalIdentifier(raw.getTraceId());
        String spanId = normalizeOptionalIdentifier(raw.getSpanId());
        Map<String, Object> enrichedMetadata = enrichmentService.enrichTelemetryMap(
                raw.getMetadata(),
                context,
                processedAt
        );

        return new NormalizedLog(
                processingRecord.getId(),
                raw.getId(),
                context.organizationId(),
                context.applicationId(),
                context.applicationName(),
                originalLevel,
                normalizedLevel,
                originalUtc,
                normalizedUtc,
                rawService,
                normalizedService,
                raw.getEnvironment() != null ? raw.getEnvironment() : context.environment(),
                rawLogger,
                normalizedLogger,
                traceId,
                spanId,
                raw.getMessage(),
                enrichedMetadata,
                context.ingestionSource(),
                processedAt
        );
    }

    /**
     * Maps common logging framework severity synonyms into TraceLens standard {@link LogLevel}.
     */
    public LogLevel normalizeSeverity(String rawLevel) {
        if (rawLevel == null || rawLevel.isBlank()) {
            throw new TelemetryRejectionException("Log severity is required");
        }
        return switch (rawLevel.trim().toUpperCase(Locale.ROOT)) {
            case "TRACE", "FINER", "FINEST", "VERBOSE" -> LogLevel.TRACE;
            case "DEBUG", "FINE", "CONFIG" -> LogLevel.DEBUG;
            case "INFO", "INFORMATION", "NOTICE" -> LogLevel.INFO;
            case "WARN", "WARNING" -> LogLevel.WARN;
            case "ERROR", "ERR", "SEVERE" -> LogLevel.ERROR;
            case "FATAL", "CRITICAL", "CRIT", "ALERT", "EMERG", "EMERGENCY" -> LogLevel.FATAL;
            default -> throw new TelemetryRejectionException("Unsupported log severity: " + rawLevel.trim());
        };
    }

    public static String normalizeServiceName(String serviceName) {
        String normalized = serviceName.trim()
                .toLowerCase(Locale.ROOT)
                .replaceAll("[\\s_]+", "-")
                .replaceAll("-{2,}", "-");
        return normalized.length() <= 120 ? normalized : normalized.substring(0, 120);
    }

    public static String normalizeLoggerName(String loggerName) {
        String trimmed = loggerName.trim().replaceAll("\\s+", ".");
        return trimmed.length() <= 255 ? trimmed : trimmed.substring(0, 255);
    }

    private static String resolveOriginalLevel(TelemetryLog raw) {
        if (raw.getMetadata() != null) {
            Object original = raw.getMetadata().get("originalSeverity");
            if (original == null) {
                original = raw.getMetadata().get("rawLevel");
            }
            if (original instanceof String s && !s.isBlank()) {
                String trimmed = s.trim();
                return trimmed.length() <= 32 ? trimmed : trimmed.substring(0, 32);
            }
        }
        return raw.getLevel().name();
    }

    private static String normalizeOptionalIdentifier(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
