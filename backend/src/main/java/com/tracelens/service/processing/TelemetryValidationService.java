package com.tracelens.service.processing;

import com.tracelens.commons.config.ProcessingProperties;
import com.tracelens.entity.telemetry.TelemetryLog;
import com.tracelens.entity.telemetry.TelemetryMetric;
import com.tracelens.entity.telemetry.TelemetrySpan;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.regex.Pattern;

/**
 * Centralized semantic validator for logs, metrics, and distributed trace spans before normalization.
 */
@Service
public class TelemetryValidationService {

    private static final Instant MIN_VALID_TIMESTAMP = Instant.parse("2000-01-01T00:00:00Z");
    private static final int MAX_LOG_MESSAGE_LENGTH = 65_536;
    private static final Pattern TRACE_OR_SPAN_ID_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{1,64}$");
    private static final Pattern METRIC_NAME_PATTERN = Pattern.compile("^[A-Za-z][A-Za-z0-9_.:/-]{0,159}$");

    private final ProcessingProperties properties;

    public TelemetryValidationService(ProcessingProperties properties) {
        this.properties = properties;
    }

    public void validateLog(TelemetryLog raw, Instant referenceNow) {
        if (raw == null) {
            throw new TelemetryRejectionException("Raw log record is missing");
        }
        validateTimestamp(raw.getEventTimestamp(), "eventTimestamp", referenceNow);
        if (raw.getLevel() == null) {
            throw new TelemetryRejectionException("Log level is required");
        }
        if (raw.getMessage() == null || raw.getMessage().isBlank()) {
            throw new TelemetryRejectionException("Log message must not be blank");
        }
        if (raw.getMessage().length() > MAX_LOG_MESSAGE_LENGTH) {
            throw new TelemetryRejectionException("Log message exceeds maximum allowed length");
        }
        if (raw.getLoggerName() == null || raw.getLoggerName().isBlank()) {
            throw new TelemetryRejectionException("loggerName must not be blank");
        }
        if (raw.getServiceName() == null || raw.getServiceName().isBlank()) {
            throw new TelemetryRejectionException("serviceName must not be blank");
        }
        if (raw.getEnvironment() == null) {
            throw new TelemetryRejectionException("environment is required");
        }
        validateOptionalId(raw.getTraceId(), "traceId");
        validateOptionalId(raw.getSpanId(), "spanId");
    }

    public void validateMetric(TelemetryMetric raw, Instant referenceNow) {
        if (raw == null) {
            throw new TelemetryRejectionException("Raw metric record is missing");
        }
        validateTimestamp(raw.getMetricTimestamp(), "metricTimestamp", referenceNow);
        if (raw.getMetricName() == null || !METRIC_NAME_PATTERN.matcher(raw.getMetricName().trim()).matches()) {
            throw new TelemetryRejectionException("metricName is missing or contains invalid characters");
        }
        if (raw.getMetricType() == null) {
            throw new TelemetryRejectionException("metricType is required");
        }
        if (raw.getMetricValue() == null || !Double.isFinite(raw.getMetricValue())) {
            throw new TelemetryRejectionException("metricValue must be a finite numeric value");
        }
        if (raw.getMetricType().name().equals("COUNTER") && raw.getMetricValue() < 0.0) {
            throw new TelemetryRejectionException("COUNTER metricValue must not be negative");
        }
        if (raw.getServiceName() == null || raw.getServiceName().isBlank()) {
            throw new TelemetryRejectionException("serviceName must not be blank");
        }
        if (raw.getEnvironment() == null) {
            throw new TelemetryRejectionException("environment is required");
        }
    }

    public void validateSpan(TelemetrySpan raw, Instant referenceNow) {
        if (raw == null) {
            throw new TelemetryRejectionException("Raw span record is missing");
        }
        validateRequiredId(raw.getTraceId(), "traceId");
        validateRequiredId(raw.getSpanId(), "spanId");
        validateOptionalId(raw.getParentSpanId(), "parentSpanId");
        if (raw.getParentSpanId() != null && raw.getParentSpanId().trim().equals(raw.getSpanId().trim())) {
            throw new TelemetryRejectionException("parentSpanId must not equal spanId");
        }
        if (raw.getOperationName() == null || raw.getOperationName().isBlank()) {
            throw new TelemetryRejectionException("operationName must not be blank");
        }
        if (raw.getServiceName() == null || raw.getServiceName().isBlank()) {
            throw new TelemetryRejectionException("serviceName must not be blank");
        }
        validateTimestamp(raw.getStartTime(), "startTime", referenceNow);
        validateTimestamp(raw.getEndTime(), "endTime", referenceNow);
        if (raw.getEndTime().isBefore(raw.getStartTime())) {
            throw new TelemetryRejectionException("endTime must not precede startTime");
        }
        if (raw.getDurationMs() < 0L) {
            throw new TelemetryRejectionException("durationMs must be non-negative");
        }
        long elapsedMs = Math.max(0L, Duration.between(raw.getStartTime(), raw.getEndTime()).toMillis());
        if (elapsedMs > 0L && Math.abs(raw.getDurationMs() - elapsedMs) > properties.maxSpanDurationDriftMs()) {
            throw new TelemetryRejectionException("durationMs is inconsistent with startTime and endTime");
        }
        if (raw.getStatus() == null) {
            throw new TelemetryRejectionException("Span status is required");
        }
    }

    public Instant normalizeToUtc(Instant timestamp, String fieldName, Instant referenceNow) {
        validateTimestamp(timestamp, fieldName, referenceNow);
        return timestamp;
    }

    public Instant parseIsoTimestampToUtc(String rawTimestamp, String fieldName, Instant referenceNow) {
        if (rawTimestamp == null || rawTimestamp.isBlank()) {
            throw new TelemetryRejectionException(fieldName + " is required");
        }
        try {
            Instant instant = OffsetDateTime.parse(rawTimestamp.trim())
                    .withOffsetSameInstant(ZoneOffset.UTC)
                    .toInstant();
            validateTimestamp(instant, fieldName, referenceNow);
            return instant;
        } catch (DateTimeParseException ex) {
            throw new TelemetryRejectionException(fieldName + " has invalid ISO-8601 timestamp format");
        }
    }

    private void validateTimestamp(Instant timestamp, String fieldName, Instant referenceNow) {
        if (timestamp == null) {
            throw new TelemetryRejectionException(fieldName + " is required");
        }
        if (timestamp.isBefore(MIN_VALID_TIMESTAMP)) {
            throw new TelemetryRejectionException(fieldName + " is outside supported chronological bounds");
        }
        Instant maxAllowed = referenceNow.plusSeconds(properties.maxFutureSkewSeconds());
        if (timestamp.isAfter(maxAllowed)) {
            throw new TelemetryRejectionException(fieldName + " exceeds allowed future clock skew");
        }
    }

    private static void validateRequiredId(String value, String fieldName) {
        if (value == null || !TRACE_OR_SPAN_ID_PATTERN.matcher(value.trim()).matches()) {
            throw new TelemetryRejectionException(fieldName + " is missing or invalid");
        }
    }

    private static void validateOptionalId(String value, String fieldName) {
        if (value != null && !value.isBlank() && !TRACE_OR_SPAN_ID_PATTERN.matcher(value.trim()).matches()) {
            throw new TelemetryRejectionException(fieldName + " contains invalid characters or exceeds 64 chars");
        }
    }
}
