package com.tracelens.service.processing;

import com.tracelens.entity.processing.NormalizedTrace;
import com.tracelens.entity.processing.TelemetryProcessingRecord;
import com.tracelens.entity.telemetry.SpanStatus;
import com.tracelens.entity.telemetry.TelemetrySpan;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;

/**
 * Normalizes distributed trace spans, UTC bounds, duration consistency, operation names,
 * and span status values without merging distinct spans or traces.
 */
@Service
public class TraceNormalizationService {

    private final TelemetryValidationService validationService;
    private final TelemetryEnrichmentService enrichmentService;

    public TraceNormalizationService(
            TelemetryValidationService validationService,
            TelemetryEnrichmentService enrichmentService
    ) {
        this.validationService = validationService;
        this.enrichmentService = enrichmentService;
    }

    public NormalizedTrace normalize(
            TelemetryProcessingRecord processingRecord,
            TelemetrySpan raw,
            TelemetryEnrichmentService.EnrichedApplicationContext context,
            Instant processedAt
    ) {
        validationService.validateSpan(raw, processedAt);

        if (raw.getTrace() == null || raw.getTrace().getId() == null) {
            throw new TelemetryRejectionException("Span is not linked to a persisted parent trace record");
        }

        Instant startUtc = validationService.normalizeToUtc(raw.getStartTime(), "startTime", processedAt);
        Instant endUtc = validationService.normalizeToUtc(raw.getEndTime(), "endTime", processedAt);
        long elapsedMs = Math.max(0L, Duration.between(startUtc, endUtc).toMillis());
        long normalizedDurationMs = elapsedMs > 0L ? elapsedMs : raw.getDurationMs();

        String originalOp = raw.getOperationName().trim();
        String normalizedOp = normalizeOperationName(originalOp);
        String rawService = raw.getServiceName().trim();
        String normalizedService = LogNormalizationService.normalizeServiceName(rawService);
        String originalStatus = resolveOriginalStatus(raw);
        SpanStatus normalizedStatus = normalizeSpanStatus(originalStatus);

        Map<String, Object> enrichedAttributes = enrichmentService.enrichTelemetryMap(
                raw.getAttributes(),
                context,
                processedAt
        );

        return new NormalizedTrace(
                processingRecord.getId(),
                raw.getTrace().getId(),
                raw.getId(),
                context.organizationId(),
                context.applicationId(),
                context.applicationName(),
                raw.getTraceId().trim(),
                raw.getSpanId().trim(),
                raw.getParentSpanId() != null && !raw.getParentSpanId().isBlank() ? raw.getParentSpanId().trim() : null,
                originalOp,
                normalizedOp,
                rawService,
                normalizedService,
                context.environment(),
                startUtc,
                endUtc,
                raw.getDurationMs(),
                normalizedDurationMs,
                originalStatus,
                normalizedStatus,
                enrichedAttributes,
                context.ingestionSource(),
                processedAt
        );
    }

    public SpanStatus normalizeSpanStatus(String rawStatus) {
        if (rawStatus == null || rawStatus.isBlank()) {
            return SpanStatus.UNSET;
        }
        return switch (rawStatus.trim().toUpperCase(Locale.ROOT)) {
            case "OK", "SUCCESS", "PASS", "STATUS_CODE_OK" -> SpanStatus.OK;
            case "ERROR", "ERR", "FAIL", "FAILED", "FAULT", "STATUS_CODE_ERROR" -> SpanStatus.ERROR;
            case "UNSET", "NONE", "UNKNOWN", "STATUS_CODE_UNSET" -> SpanStatus.UNSET;
            default -> throw new TelemetryRejectionException("Unsupported span status: " + rawStatus.trim());
        };
    }

    public static String normalizeOperationName(String operationName) {
        String normalized = operationName.trim().replaceAll("\\s+", " ");
        return normalized.length() <= 255 ? normalized : normalized.substring(0, 255);
    }

    private static String resolveOriginalStatus(TelemetrySpan raw) {
        if (raw.getAttributes() != null) {
            Object rawStatus = raw.getAttributes().get("originalStatus");
            if (rawStatus instanceof String s && !s.isBlank()) {
                String trimmed = s.trim();
                return trimmed.length() <= 32 ? trimmed : trimmed.substring(0, 32);
            }
        }
        return raw.getStatus().name();
    }
}
