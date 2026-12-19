package com.tracelens.service.processing;

import com.tracelens.entity.processing.NormalizedMetric;
import com.tracelens.entity.processing.TelemetryProcessingRecord;
import com.tracelens.entity.telemetry.TelemetryMetric;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Locale;
import java.util.Map;

/**
 * Normalizes metric names, numeric values, unambiguous units, UTC timestamps, and labels
 * while preserving original metric fields.
 */
@Service
public class MetricNormalizationService {

    private final TelemetryValidationService validationService;
    private final TelemetryEnrichmentService enrichmentService;

    public MetricNormalizationService(
            TelemetryValidationService validationService,
            TelemetryEnrichmentService enrichmentService
    ) {
        this.validationService = validationService;
        this.enrichmentService = enrichmentService;
    }

    public NormalizedMetric normalize(
            TelemetryProcessingRecord processingRecord,
            TelemetryMetric raw,
            TelemetryEnrichmentService.EnrichedApplicationContext context,
            Instant processedAt
    ) {
        validationService.validateMetric(raw, processedAt);

        String originalName = raw.getMetricName().trim();
        String normalizedName = normalizeMetricName(originalName);
        Instant normalizedUtc = validationService.normalizeToUtc(raw.getMetricTimestamp(), "metricTimestamp", processedAt);

        NormalizedQuantity quantity = normalizeUnit(raw.getMetricValue(), raw.getUnit());
        String rawService = raw.getServiceName().trim();
        String normalizedService = LogNormalizationService.normalizeServiceName(rawService);
        Map<String, Object> enrichedLabels = enrichmentService.enrichTelemetryMap(
                raw.getLabels(),
                context,
                processedAt
        );

        return new NormalizedMetric(
                processingRecord.getId(),
                raw.getId(),
                context.organizationId(),
                context.applicationId(),
                context.applicationName(),
                originalName,
                normalizedName,
                raw.getMetricType(),
                raw.getMetricValue(),
                quantity.value(),
                raw.getUnit() != null ? raw.getUnit().trim() : null,
                quantity.unit(),
                normalizedUtc,
                rawService,
                normalizedService,
                raw.getEnvironment() != null ? raw.getEnvironment() : context.environment(),
                enrichedLabels,
                context.ingestionSource(),
                processedAt
        );
    }

    public String normalizeMetricName(String rawName) {
        String normalized = rawName.trim()
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", "_")
                .replaceAll("\\.{2,}", ".");
        return normalized.length() <= 160 ? normalized : normalized.substring(0, 160);
    }

    /**
     * Converts unambiguous duration and byte-size units to canonical base units ({@code ms}, {@code bytes}),
     * leaving custom application units intact.
     */
    public NormalizedQuantity normalizeUnit(double value, String rawUnit) {
        if (rawUnit == null || rawUnit.isBlank()) {
            return new NormalizedQuantity(value, null);
        }
        String clean = rawUnit.trim().toLowerCase(Locale.ROOT);
        return switch (clean) {
            case "ns", "nanosecond", "nanoseconds" -> new NormalizedQuantity(value / 1_000_000.0, "ms");
            case "us", "µs", "microsecond", "microseconds" -> new NormalizedQuantity(value / 1_000.0, "ms");
            case "ms", "millisecond", "milliseconds" -> new NormalizedQuantity(value, "ms");
            case "s", "sec", "secs", "second", "seconds" -> new NormalizedQuantity(value * 1_000.0, "ms");
            case "m", "min", "mins", "minute", "minutes" -> new NormalizedQuantity(value * 60_000.0, "ms");
            case "h", "hr", "hrs", "hour", "hours" -> new NormalizedQuantity(value * 3_600_000.0, "ms");
            case "b", "byte", "bytes" -> new NormalizedQuantity(value, "bytes");
            case "kb", "kilobyte", "kilobytes" -> new NormalizedQuantity(value * 1_000.0, "bytes");
            case "kib", "kibibyte", "kibibytes" -> new NormalizedQuantity(value * 1_024.0, "bytes");
            case "mb", "megabyte", "megabytes" -> new NormalizedQuantity(value * 1_000_000.0, "bytes");
            case "mib", "mebibyte", "mebibytes" -> new NormalizedQuantity(value * 1_048_576.0, "bytes");
            case "gb", "gigabyte", "gigabytes" -> new NormalizedQuantity(value * 1_000_000_000.0, "bytes");
            case "gib", "gibibyte", "gibibytes" -> new NormalizedQuantity(value * 1_073_741_824.0, "bytes");
            case "%", "pct", "percent", "percentage" -> new NormalizedQuantity(value, "percent");
            case "count", "cnt", "1" -> new NormalizedQuantity(value, "count");
            default -> new NormalizedQuantity(value, clean.length() <= 40 ? clean : clean.substring(0, 40));
        };
    }

    public record NormalizedQuantity(double value, String unit) {
    }
}
