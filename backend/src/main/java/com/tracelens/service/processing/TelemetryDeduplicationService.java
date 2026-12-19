package com.tracelens.service.processing;

import com.tracelens.commons.config.ProcessingProperties;
import com.tracelens.commons.util.TokenHashUtils;
import com.tracelens.entity.processing.NormalizedLog;
import com.tracelens.entity.processing.NormalizedMetric;
import com.tracelens.entity.processing.NormalizedTrace;
import com.tracelens.entity.processing.TelemetryType;
import com.tracelens.entity.telemetry.TelemetryLog;
import com.tracelens.entity.telemetry.TelemetryMetric;
import com.tracelens.entity.telemetry.TelemetrySpan;
import com.tracelens.repository.processing.TelemetryProcessingRecordRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Deterministic SHA-256 fingerprinting and configurable deduplication window enforcement.
 */
@Service
public class TelemetryDeduplicationService {

    private final TelemetryProcessingRecordRepository processingRecordRepository;
    private final ProcessingProperties properties;

    public TelemetryDeduplicationService(
            TelemetryProcessingRecordRepository processingRecordRepository,
            ProcessingProperties properties
    ) {
        this.processingRecordRepository = processingRecordRepository;
        this.properties = properties;
    }

    public String computeLogFingerprint(TelemetryLog raw, NormalizedLog normalized) {
        String messageHash = TokenHashUtils.sha256Hex(normalized.getMessage());
        String canonicalMetadata = canonicalizeMap(raw.getMetadata());
        String payload = String.join("|",
                "LOG",
                normalized.getApplicationId().toString(),
                Long.toString(normalized.getNormalizedTimestampUtc().toEpochMilli()),
                normalized.getNormalizedLevel().name(),
                normalized.getNormalizedLoggerName(),
                normalized.getNormalizedServiceName(),
                normalized.getEnvironment().name(),
                safeStr(normalized.getTraceId()),
                safeStr(normalized.getSpanId()),
                messageHash,
                canonicalMetadata
        );
        return TokenHashUtils.sha256Hex(payload);
    }

    public String computeMetricFingerprint(TelemetryMetric raw, NormalizedMetric normalized) {
        String canonicalLabels = canonicalizeMap(raw.getLabels());
        String payload = String.join("|",
                "METRIC",
                normalized.getApplicationId().toString(),
                normalized.getNormalizedName(),
                normalized.getMetricType().name(),
                Long.toString(normalized.getNormalizedTimestampUtc().toEpochMilli()),
                Long.toString(Double.doubleToLongBits(normalized.getNormalizedValue())),
                safeStr(normalized.getNormalizedUnit()),
                normalized.getNormalizedServiceName(),
                normalized.getEnvironment().name(),
                canonicalLabels
        );
        return TokenHashUtils.sha256Hex(payload);
    }

    public String computeSpanFingerprint(TelemetrySpan raw, NormalizedTrace normalized) {
        String payload = String.join("|",
                "SPAN",
                normalized.getApplicationId().toString(),
                normalized.getTraceId(),
                normalized.getSpanId(),
                Long.toString(normalized.getStartTimeUtc().toEpochMilli()),
                Long.toString(normalized.getEndTimeUtc().toEpochMilli())
        );
        return TokenHashUtils.sha256Hex(payload);
    }

    public boolean isDuplicateWithinWindow(
            UUID applicationId,
            TelemetryType telemetryType,
            String fingerprintHash,
            UUID currentRecordId,
            Instant referenceTime
    ) {
        if (properties.deduplicationWindowSeconds() <= 0L || fingerprintHash == null) {
            return false;
        }
        Instant windowStart = referenceTime.minusSeconds(properties.deduplicationWindowSeconds());
        return processingRecordRepository.existsRecentProcessedDuplicate(
                applicationId,
                telemetryType,
                fingerprintHash,
                windowStart,
                currentRecordId
        );
    }

    private static String canonicalizeMap(Map<String, Object> input) {
        if (input == null || input.isEmpty()) {
            return "{}";
        }
        TreeMap<String, String> sorted = new TreeMap<>();
        for (Map.Entry<String, Object> entry : input.entrySet()) {
            if (entry.getKey() != null) {
                sorted.put(entry.getKey().trim(), String.valueOf(entry.getValue()));
            }
        }
        return sorted.toString();
    }

    private static String safeStr(String value) {
        return value == null ? "" : value;
    }
}
