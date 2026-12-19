package com.tracelens.service.ingestion;

import com.fasterxml.jackson.databind.JsonNode;
import com.tracelens.entity.processing.TelemetryType;
import com.tracelens.entity.telemetry.TelemetryLog;
import com.tracelens.repository.application.ApplicationRepository;
import com.tracelens.repository.telemetry.TelemetryLogRepository;
import com.tracelens.request.ingestion.LogEventRequest;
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
 * Validates and batch-persists application log events into PostgreSQL.
 */
@Service
public class LogIngestionService {

    private final TelemetryLogRepository logRepository;
    private final ApplicationRepository applicationRepository;
    private final TelemetryIngestionSupport support;
    private final TelemetryProcessingService processingService;

    public LogIngestionService(
            TelemetryLogRepository logRepository,
            ApplicationRepository applicationRepository,
            TelemetryIngestionSupport support,
            TelemetryProcessingService processingService
    ) {
        this.logRepository = logRepository;
        this.applicationRepository = applicationRepository;
        this.support = support;
        this.processingService = processingService;
    }

    @Transactional
    public TelemetryIngestionResponse ingestLogs(byte[] rawBody) {
        ApplicationApiKeyContext context = support.requireApiKeyContextAndCheckRateLimit();
        List<JsonNode> nodes = support.parseBatchNodes(rawBody, "logs");

        List<TelemetryLog> validEntities = new ArrayList<>(nodes.size());
        List<IngestionRecordError> errors = new ArrayList<>();

        for (int i = 0; i < nodes.size(); i++) {
            LogEventRequest dto = support.deserializeAndValidate(nodes.get(i), i, LogEventRequest.class, errors);
            if (dto == null) {
                continue;
            }
            support.enforceApplicationOwnership(dto.applicationId(), context);

            if (!support.isTimestampWithinAllowedFutureSkew(dto.timestamp())) {
                errors.add(new IngestionRecordError(i, null, "timestamp", "timestamp is too far in the future"));
                continue;
            }

            int errorsBefore = errors.size();
            Map<String, Object> metadata = support.validateAndCopyMap(dto.metadata(), i, null, "metadata", errors);
            if (errors.size() > errorsBefore) {
                continue;
            }

            validEntities.add(new TelemetryLog(
                    context.applicationId(),
                    context.organizationId(),
                    dto.timestamp(),
                    dto.level(),
                    dto.message(),
                    dto.loggerName().trim(),
                    dto.serviceName().trim(),
                    dto.environment(),
                    support.normalizeOptionalId(dto.traceId()),
                    support.normalizeOptionalId(dto.spanId()),
                    metadata
            ));
        }

        if (!validEntities.isEmpty()) {
            List<TelemetryLog> savedLogs = logRepository.saveAll(validEntities);
            applicationRepository.updateLastIngestedAt(context.applicationId(), Instant.now());
            processingService.enqueueForProcessing(
                    TelemetryType.LOG,
                    context.organizationId(),
                    context.applicationId(),
                    savedLogs.stream().map(TelemetryLog::getId).toList()
            );
        }

        int received = nodes.size();
        int accepted = validEntities.size();
        return TelemetryIngestionResponse.of(received, accepted, received - accepted, errors);
    }
}
