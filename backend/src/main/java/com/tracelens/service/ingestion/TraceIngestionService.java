package com.tracelens.service.ingestion;

import com.fasterxml.jackson.databind.JsonNode;
import com.tracelens.entity.processing.TelemetryType;
import com.tracelens.entity.telemetry.TelemetrySpan;
import com.tracelens.entity.telemetry.TelemetryTrace;
import com.tracelens.repository.application.ApplicationRepository;
import com.tracelens.repository.telemetry.TelemetrySpanRepository;
import com.tracelens.repository.telemetry.TelemetryTraceRepository;
import com.tracelens.request.ingestion.TraceSpanEventRequest;
import com.tracelens.response.ingestion.IngestionRecordError;
import com.tracelens.response.ingestion.TelemetryIngestionResponse;
import com.tracelens.security.apikey.ApplicationApiKeyContext;
import com.tracelens.service.processing.TelemetryProcessingService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Validates and batch-persists distributed traces and spans while preventing duplicate span records.
 */
@Service
public class TraceIngestionService {

    private final TelemetryTraceRepository traceRepository;
    private final TelemetrySpanRepository spanRepository;
    private final ApplicationRepository applicationRepository;
    private final TelemetryIngestionSupport support;
    private final TelemetryProcessingService processingService;

    public TraceIngestionService(
            TelemetryTraceRepository traceRepository,
            TelemetrySpanRepository spanRepository,
            ApplicationRepository applicationRepository,
            TelemetryIngestionSupport support,
            TelemetryProcessingService processingService
    ) {
        this.traceRepository = traceRepository;
        this.spanRepository = spanRepository;
        this.applicationRepository = applicationRepository;
        this.support = support;
        this.processingService = processingService;
    }

    @Transactional
    public TelemetryIngestionResponse ingestTraces(byte[] rawBody) {
        ApplicationApiKeyContext context = support.requireApiKeyContextAndCheckRateLimit();
        List<JsonNode> nodes = support.parseBatchNodes(rawBody, "spans");

        List<ValidatedSpan> candidates = new ArrayList<>(nodes.size());
        List<IngestionRecordError> errors = new ArrayList<>();
        Set<String> traceIds = new HashSet<>();

        for (int i = 0; i < nodes.size(); i++) {
            TraceSpanEventRequest dto = support.deserializeAndValidate(nodes.get(i), i, TraceSpanEventRequest.class, errors);
            if (dto == null) {
                continue;
            }
            support.enforceApplicationOwnership(dto.applicationId(), context);

            String spanId = dto.spanId().trim();
            String traceId = dto.traceId().trim();
            String parentSpanId = support.normalizeOptionalId(dto.parentSpanId());

            if (parentSpanId != null && parentSpanId.equals(spanId)) {
                errors.add(new IngestionRecordError(i, spanId, "parentSpanId", "parentSpanId cannot equal spanId"));
                continue;
            }
            if (dto.endTime().isBefore(dto.startTime())) {
                errors.add(new IngestionRecordError(i, spanId, "endTime", "endTime must not precede startTime"));
                continue;
            }
            if (!support.isTimestampWithinAllowedFutureSkew(dto.endTime())) {
                errors.add(new IngestionRecordError(i, spanId, "endTime", "endTime is too far in the future"));
                continue;
            }

            int errorsBefore = errors.size();
            Map<String, Object> attributes = support.validateAndCopyMap(dto.attributes(), i, spanId, "attributes", errors);
            if (errors.size() > errorsBefore) {
                continue;
            }

            traceIds.add(traceId);
            candidates.add(new ValidatedSpan(i, dto, traceId, spanId, parentSpanId, attributes));
        }

        if (candidates.isEmpty()) {
            return TelemetryIngestionResponse.of(nodes.size(), 0, nodes.size(), errors);
        }

        Set<SpanKey> existingSpanKeys = loadExistingSpanKeys(context.applicationId(), traceIds);
        Map<String, TelemetryTrace> traceMap = loadOrInitializeTraceMap(context.applicationId(), traceIds);
        Set<SpanKey> seenInBatch = new HashSet<>();
        List<TelemetrySpan> spansToSave = new ArrayList<>(candidates.size());

        for (ValidatedSpan item : candidates) {
            SpanKey spanKey = new SpanKey(item.traceId(), item.spanId());
            if (existingSpanKeys.contains(spanKey) || !seenInBatch.add(spanKey)) {
                errors.add(new IngestionRecordError(
                        item.index(),
                        item.spanId(),
                        "spanId",
                        "Duplicate spanId '" + item.spanId() + "' for traceId '" + item.traceId() + "'"
                ));
                continue;
            }

            TraceSpanEventRequest dto = item.dto();
            boolean isRootSpan = item.parentSpanId() == null;
            TelemetryTrace trace = traceMap.get(item.traceId());
            if (trace == null) {
                trace = new TelemetryTrace(
                        context.applicationId(),
                        context.organizationId(),
                        item.traceId(),
                        dto.serviceName().trim(),
                        isRootSpan ? dto.operationName().trim() : null,
                        dto.startTime(),
                        dto.endTime(),
                        dto.duration(),
                        dto.status()
                );
                traceMap.put(item.traceId(), trace);
            } else {
                trace.absorbSpan(
                        dto.startTime(),
                        dto.endTime(),
                        dto.duration(),
                        dto.status(),
                        dto.operationName().trim(),
                        isRootSpan
                );
            }

            spansToSave.add(new TelemetrySpan(
                    trace,
                    context.applicationId(),
                    context.organizationId(),
                    item.traceId(),
                    item.spanId(),
                    item.parentSpanId(),
                    dto.operationName().trim(),
                    dto.serviceName().trim(),
                    dto.startTime(),
                    dto.endTime(),
                    dto.duration(),
                    dto.status(),
                    item.attributes()
            ));
        }

        if (!spansToSave.isEmpty()) {
            traceRepository.saveAll(new ArrayList<>(traceMap.values()));
            List<TelemetrySpan> savedSpans = spanRepository.saveAll(spansToSave);
            applicationRepository.updateLastIngestedAt(context.applicationId(), Instant.now());
            processingService.enqueueForProcessing(
                    TelemetryType.SPAN,
                    context.organizationId(),
                    context.applicationId(),
                    savedSpans.stream().map(TelemetrySpan::getId).toList()
            );
        }

        int received = nodes.size();
        int accepted = spansToSave.size();
        return TelemetryIngestionResponse.of(received, accepted, received - accepted, errors);
    }

    private Set<SpanKey> loadExistingSpanKeys(java.util.UUID applicationId, Set<String> traceIds) {
        Set<SpanKey> existing = new HashSet<>();
        for (Object[] row : spanRepository.findExistingSpanKeys(applicationId, traceIds)) {
            existing.add(new SpanKey((String) row[0], (String) row[1]));
        }
        return existing;
    }

    private Map<String, TelemetryTrace> loadOrInitializeTraceMap(java.util.UUID applicationId, Set<String> traceIds) {
        Map<String, TelemetryTrace> map = new HashMap<>();
        for (TelemetryTrace trace : traceRepository.findAllByApplicationIdAndTraceIdIn(applicationId, traceIds)) {
            map.put(trace.getTraceId(), trace);
        }
        return map;
    }

    private record SpanKey(String traceId, String spanId) {
    }

    private record ValidatedSpan(
            int index,
            TraceSpanEventRequest dto,
            String traceId,
            String spanId,
            String parentSpanId,
            Map<String, Object> attributes
    ) {
    }
}
