package com.tracelens.service.ingestion;

import com.fasterxml.jackson.databind.JsonNode;
import com.tracelens.entity.processing.TelemetryType;
import com.tracelens.entity.telemetry.TelemetryMetric;
import com.tracelens.repository.application.ApplicationRepository;
import com.tracelens.repository.telemetry.TelemetryMetricRepository;
import com.tracelens.request.ingestion.MetricEventRequest;
import com.tracelens.response.ingestion.IngestionRecordError;
import com.tracelens.response.ingestion.TelemetryIngestionResponse;
import com.tracelens.security.apikey.ApplicationApiKeyContext;
import com.tracelens.service.processing.TelemetryProcessingService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Validates and batch-persists numeric telemetry metrics into PostgreSQL.
 */
@Service
public class MetricIngestionService {

    private final TelemetryMetricRepository metricRepository;
    private final ApplicationRepository applicationRepository;
    private final TelemetryIngestionSupport support;
    private final TelemetryProcessingService processingService;

    public MetricIngestionService(
            TelemetryMetricRepository metricRepository,
            ApplicationRepository applicationRepository,
            TelemetryIngestionSupport support,
            TelemetryProcessingService processingService
    ) {
        this.metricRepository = metricRepository;
        this.applicationRepository = applicationRepository;
        this.support = support;
        this.processingService = processingService;
    }

    @Transactional
    public TelemetryIngestionResponse ingestMetrics(byte[] rawBody) {
        ApplicationApiKeyContext context = support.requireApiKeyContextAndCheckRateLimit();
        List<JsonNode> nodes = support.parseBatchNodes(rawBody, "metrics");

        List<TelemetryMetric> validEntities = new ArrayList<>(nodes.size());
        List<IngestionRecordError> errors = new ArrayList<>();

        for (int i = 0; i < nodes.size(); i++) {
            MetricEventRequest dto = support.deserializeAndValidate(nodes.get(i), i, MetricEventRequest.class, errors);
            if (dto == null) {
                continue;
            }
            support.enforceApplicationOwnership(dto.applicationId(), context);

            if (!Double.isFinite(dto.value())) {
                errors.add(new IngestionRecordError(i, dto.metricName(), "value", "value must be finite"));
                continue;
            }
            if (!support.isTimestampWithinAllowedFutureSkew(dto.timestamp())) {
                errors.add(new IngestionRecordError(i, dto.metricName(), "timestamp", "timestamp is too far in the future"));
                continue;
            }

            int errorsBefore = errors.size();
            Map<String, Object> labels = support.validateAndCopyMap(dto.labels(), i, dto.metricName(), "labels", errors);
            if (errors.size() > errorsBefore) {
                continue;
            }

            validEntities.add(new TelemetryMetric(
                    context.applicationId(),
                    context.organizationId(),
                    dto.metricName().trim(),
                    dto.metricType(),
                    dto.value(),
                    dto.timestamp(),
                    support.normalizeOptionalId(dto.unit()),
                    dto.serviceName().trim(),
                    dto.environment(),
                    labels
            ));
        }

        if (!validEntities.isEmpty()) {
            List<TelemetryMetric> savedMetrics = metricRepository.saveAll(validEntities);
            applicationRepository.updateLastIngestedAt(context.applicationId(), Instant.now());
            processingService.enqueueForProcessing(
                    TelemetryType.METRIC,
                    context.organizationId(),
                    context.applicationId(),
                    savedMetrics.stream().map(TelemetryMetric::getId).toList()
            );
        }

        int received = nodes.size();
        int accepted = validEntities.size();
        return TelemetryIngestionResponse.of(received, accepted, received - accepted, errors);
    }
}
