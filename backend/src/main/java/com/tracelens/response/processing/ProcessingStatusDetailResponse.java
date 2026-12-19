package com.tracelens.response.processing;

import com.tracelens.entity.application.EnvironmentType;
import com.tracelens.entity.processing.NormalizedLog;
import com.tracelens.entity.processing.NormalizedMetric;
import com.tracelens.entity.processing.NormalizedTrace;
import com.tracelens.entity.telemetry.LogLevel;
import com.tracelens.entity.telemetry.MetricType;
import com.tracelens.entity.telemetry.SpanStatus;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Detailed status inspection response including normalized telemetry output when available.
 */
public record ProcessingStatusDetailResponse(
        ProcessingRecordResponse record,
        NormalizedLogSummary normalizedLog,
        NormalizedMetricSummary normalizedMetric,
        NormalizedTraceSummary normalizedTrace
) {

    public record NormalizedLogSummary(
            UUID id,
            String applicationName,
            String originalLevel,
            LogLevel normalizedLevel,
            Instant originalTimestampUtc,
            Instant normalizedTimestampUtc,
            String serviceName,
            String normalizedServiceName,
            EnvironmentType environment,
            String loggerName,
            String normalizedLoggerName,
            String traceId,
            String spanId,
            String message,
            Map<String, Object> enrichedMetadata,
            String ingestionSource,
            Instant processedAt
    ) {
        public static NormalizedLogSummary from(NormalizedLog entity) {
            return new NormalizedLogSummary(
                    entity.getId(),
                    entity.getApplicationName(),
                    entity.getOriginalLevel(),
                    entity.getNormalizedLevel(),
                    entity.getOriginalTimestampUtc(),
                    entity.getNormalizedTimestampUtc(),
                    entity.getServiceName(),
                    entity.getNormalizedServiceName(),
                    entity.getEnvironment(),
                    entity.getLoggerName(),
                    entity.getNormalizedLoggerName(),
                    entity.getTraceId(),
                    entity.getSpanId(),
                    entity.getMessage(),
                    entity.getEnrichedMetadata(),
                    entity.getIngestionSource(),
                    entity.getProcessedAt()
            );
        }
    }

    public record NormalizedMetricSummary(
            UUID id,
            String applicationName,
            String originalName,
            String normalizedName,
            MetricType metricType,
            Double originalValue,
            Double normalizedValue,
            String originalUnit,
            String normalizedUnit,
            Instant normalizedTimestampUtc,
            String serviceName,
            String normalizedServiceName,
            EnvironmentType environment,
            Map<String, Object> enrichedLabels,
            String ingestionSource,
            Instant processedAt
    ) {
        public static NormalizedMetricSummary from(NormalizedMetric entity) {
            return new NormalizedMetricSummary(
                    entity.getId(),
                    entity.getApplicationName(),
                    entity.getOriginalName(),
                    entity.getNormalizedName(),
                    entity.getMetricType(),
                    entity.getOriginalValue(),
                    entity.getNormalizedValue(),
                    entity.getOriginalUnit(),
                    entity.getNormalizedUnit(),
                    entity.getNormalizedTimestampUtc(),
                    entity.getServiceName(),
                    entity.getNormalizedServiceName(),
                    entity.getEnvironment(),
                    entity.getEnrichedLabels(),
                    entity.getIngestionSource(),
                    entity.getProcessedAt()
            );
        }
    }

    public record NormalizedTraceSummary(
            UUID id,
            String applicationName,
            String traceId,
            String spanId,
            String parentSpanId,
            String originalOperationName,
            String normalizedOperationName,
            String serviceName,
            String normalizedServiceName,
            EnvironmentType environment,
            Instant startTimeUtc,
            Instant endTimeUtc,
            long originalDurationMs,
            long normalizedDurationMs,
            String originalStatus,
            SpanStatus normalizedStatus,
            Map<String, Object> enrichedAttributes,
            String ingestionSource,
            Instant processedAt
    ) {
        public static NormalizedTraceSummary from(NormalizedTrace entity) {
            return new NormalizedTraceSummary(
                    entity.getId(),
                    entity.getApplicationName(),
                    entity.getTraceId(),
                    entity.getSpanId(),
                    entity.getParentSpanId(),
                    entity.getOriginalOperationName(),
                    entity.getNormalizedOperationName(),
                    entity.getServiceName(),
                    entity.getNormalizedServiceName(),
                    entity.getEnvironment(),
                    entity.getStartTimeUtc(),
                    entity.getEndTimeUtc(),
                    entity.getOriginalDurationMs(),
                    entity.getNormalizedDurationMs(),
                    entity.getOriginalStatus(),
                    entity.getNormalizedStatus(),
                    entity.getEnrichedAttributes(),
                    entity.getIngestionSource(),
                    entity.getProcessedAt()
            );
        }
    }
}
