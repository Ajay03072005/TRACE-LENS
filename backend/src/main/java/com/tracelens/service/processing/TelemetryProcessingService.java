package com.tracelens.service.processing;

import com.tracelens.commons.config.ProcessingProperties;
import com.tracelens.entity.processing.NormalizedLog;
import com.tracelens.entity.processing.NormalizedMetric;
import com.tracelens.entity.processing.NormalizedTrace;
import com.tracelens.entity.processing.ProcessingStatus;
import com.tracelens.entity.processing.TelemetryProcessingRecord;
import com.tracelens.entity.processing.TelemetryType;
import com.tracelens.entity.telemetry.TelemetryLog;
import com.tracelens.entity.telemetry.TelemetryMetric;
import com.tracelens.entity.telemetry.TelemetrySpan;
import com.tracelens.repository.processing.NormalizedLogRepository;
import com.tracelens.repository.processing.NormalizedMetricRepository;
import com.tracelens.repository.processing.NormalizedTraceRepository;
import com.tracelens.repository.processing.TelemetryProcessingRecordRepository;
import com.tracelens.repository.telemetry.TelemetryLogRepository;
import com.tracelens.repository.telemetry.TelemetryMetricRepository;
import com.tracelens.repository.telemetry.TelemetrySpanRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Orchestrates lifecycle state transitions, atomic concurrency claims, deduplication,
 * normalization, enrichment, and retry-safe persistence for ingested telemetry.
 */
@Service
public class TelemetryProcessingService {

    private static final Logger log = LoggerFactory.getLogger(TelemetryProcessingService.class);
    private static final Set<ProcessingStatus> TERMINAL_STATUSES = EnumSet.of(
            ProcessingStatus.PROCESSED,
            ProcessingStatus.REJECTED,
            ProcessingStatus.SKIPPED
    );

    private final TelemetryProcessingRecordRepository processingRecordRepository;
    private final TelemetryLogRepository rawLogRepository;
    private final TelemetryMetricRepository rawMetricRepository;
    private final TelemetrySpanRepository rawSpanRepository;
    private final NormalizedLogRepository normalizedLogRepository;
    private final NormalizedMetricRepository normalizedMetricRepository;
    private final NormalizedTraceRepository normalizedTraceRepository;
    private final LogNormalizationService logNormalizationService;
    private final MetricNormalizationService metricNormalizationService;
    private final TraceNormalizationService traceNormalizationService;
    private final TelemetryEnrichmentService enrichmentService;
    private final TelemetryDeduplicationService deduplicationService;
    private final ProcessingProperties properties;
    private final ApplicationEventPublisher eventPublisher;
    private final TransactionTemplate requiresNewTx;

    public TelemetryProcessingService(
            TelemetryProcessingRecordRepository processingRecordRepository,
            TelemetryLogRepository rawLogRepository,
            TelemetryMetricRepository rawMetricRepository,
            TelemetrySpanRepository rawSpanRepository,
            NormalizedLogRepository normalizedLogRepository,
            NormalizedMetricRepository normalizedMetricRepository,
            NormalizedTraceRepository normalizedTraceRepository,
            LogNormalizationService logNormalizationService,
            MetricNormalizationService metricNormalizationService,
            TraceNormalizationService traceNormalizationService,
            TelemetryEnrichmentService enrichmentService,
            TelemetryDeduplicationService deduplicationService,
            ProcessingProperties properties,
            ApplicationEventPublisher eventPublisher,
            PlatformTransactionManager transactionManager
    ) {
        this.processingRecordRepository = processingRecordRepository;
        this.rawLogRepository = rawLogRepository;
        this.rawMetricRepository = rawMetricRepository;
        this.rawSpanRepository = rawSpanRepository;
        this.normalizedLogRepository = normalizedLogRepository;
        this.normalizedMetricRepository = normalizedMetricRepository;
        this.normalizedTraceRepository = normalizedTraceRepository;
        this.logNormalizationService = logNormalizationService;
        this.metricNormalizationService = metricNormalizationService;
        this.traceNormalizationService = traceNormalizationService;
        this.enrichmentService = enrichmentService;
        this.deduplicationService = deduplicationService;
        this.properties = properties;
        this.eventPublisher = eventPublisher;
        this.requiresNewTx = new TransactionTemplate(transactionManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * Registers raw ingested record IDs in {@code PENDING} state inside the active ingestion transaction
     * and emits an event for post-commit asynchronous dispatch.
     */
    @Transactional
    public List<UUID> enqueueForProcessing(
            TelemetryType telemetryType,
            UUID organizationId,
            UUID applicationId,
            List<UUID> sourceRecordIds
    ) {
        if (sourceRecordIds == null || sourceRecordIds.isEmpty()) {
            return List.of();
        }
        List<TelemetryProcessingRecord> records = new ArrayList<>(sourceRecordIds.size());
        for (UUID sourceId : sourceRecordIds) {
            if (sourceId == null) {
                continue;
            }
            TelemetryProcessingRecord record = new TelemetryProcessingRecord(
                    organizationId,
                    applicationId,
                    telemetryType,
                    sourceId
            );
            record.markPending();
            records.add(record);
        }
        if (records.isEmpty()) {
            return List.of();
        }
        List<TelemetryProcessingRecord> saved = processingRecordRepository.saveAll(records);
        List<UUID> ids = saved.stream().map(TelemetryProcessingRecord::getId).toList();
        eventPublisher.publishEvent(new TelemetryProcessingEvent(ids));
        return ids;
    }

    /**
     * Polls queued or retry-eligible failed records in bounded batches.
     */
    public int processPendingBatch() {
        List<UUID> candidateIds = processingRecordRepository.findProcessableRecordIds(
                properties.maxRetries(),
                PageRequest.of(0, properties.batchSize())
        );
        int processedCount = 0;
        for (UUID recordId : candidateIds) {
            if (processRecord(recordId)) {
                processedCount++;
            }
        }
        return processedCount;
    }

    /**
     * Claims and processes a single telemetry processing record safely with optimistic/atomic guard.
     *
     * @return {@code true} if this invocation claimed and transitioned the record, {@code false} if already claimed or terminal
     */
    public boolean processRecord(UUID processingRecordId) {
        if (processingRecordId == null) {
            return false;
        }
        Instant claimTime = Instant.now();
        Integer claimed = requiresNewTx.execute(status ->
                processingRecordRepository.claimForProcessing(processingRecordId, claimTime, properties.maxRetries())
        );
        if (claimed == null || claimed == 0) {
            return false;
        }

        try {
            requiresNewTx.executeWithoutResult(status -> executeNormalizedPipeline(processingRecordId));
            return true;
        } catch (TelemetryRejectionException ex) {
            markTerminalOutcome(processingRecordId, ProcessingStatus.REJECTED, ex.getMessage());
            return true;
        } catch (RuntimeException ex) {
            log.warn("Processing failed for record {}: {}", processingRecordId, ex.getClass().getSimpleName());
            String safeReason = "Processing failed (" + ex.getClass().getSimpleName() + ")";
            markTerminalOutcome(processingRecordId, ProcessingStatus.FAILED, safeReason);
            return true;
        }
    }

    private void executeNormalizedPipeline(UUID processingRecordId) {
        TelemetryProcessingRecord record = processingRecordRepository.findById(processingRecordId)
                .orElseThrow(() -> new TelemetryRejectionException("Processing record no longer exists"));

        if (TERMINAL_STATUSES.contains(record.getStatus())) {
            return;
        }

        Instant now = Instant.now();
        TelemetryEnrichmentService.EnrichedApplicationContext enrichedContext =
                enrichmentService.resolveAndValidateOwnership(
                        record.getOrganizationId(),
                        record.getApplicationId(),
                        TelemetryEnrichmentService.DEFAULT_INGESTION_SOURCE
                );

        switch (record.getTelemetryType()) {
            case LOG -> processLogRecord(record, enrichedContext, now);
            case METRIC -> processMetricRecord(record, enrichedContext, now);
            case SPAN, TRACE -> processSpanRecord(record, enrichedContext, now);
        }

        processingRecordRepository.save(record);
    }

    private void processLogRecord(
            TelemetryProcessingRecord record,
            TelemetryEnrichmentService.EnrichedApplicationContext context,
            Instant processedAt
    ) {
        TelemetryLog raw = rawLogRepository.findById(record.getSourceRecordId())
                .orElseThrow(() -> new TelemetryRejectionException("Raw telemetry log record not found"));

        ensureOwnershipMatch(record, raw.getOrganizationId(), raw.getApplicationId());
        NormalizedLog normalized = logNormalizationService.normalize(record, raw, context, processedAt);
        String fingerprint = deduplicationService.computeLogFingerprint(raw, normalized);

        if (deduplicationService.isDuplicateWithinWindow(
                context.applicationId(),
                record.getTelemetryType(),
                fingerprint,
                record.getId(),
                processedAt)) {
            record.markSkipped(fingerprint, "Duplicate telemetry detected within deduplication window", processedAt);
            return;
        }

        if (!normalizedLogRepository.existsByRawLogId(raw.getId())) {
            normalizedLogRepository.save(normalized);
        }
        record.markProcessed(fingerprint, processedAt);
    }

    private void processMetricRecord(
            TelemetryProcessingRecord record,
            TelemetryEnrichmentService.EnrichedApplicationContext context,
            Instant processedAt
    ) {
        TelemetryMetric raw = rawMetricRepository.findById(record.getSourceRecordId())
                .orElseThrow(() -> new TelemetryRejectionException("Raw telemetry metric record not found"));

        ensureOwnershipMatch(record, raw.getOrganizationId(), raw.getApplicationId());
        NormalizedMetric normalized = metricNormalizationService.normalize(record, raw, context, processedAt);
        String fingerprint = deduplicationService.computeMetricFingerprint(raw, normalized);

        if (deduplicationService.isDuplicateWithinWindow(
                context.applicationId(),
                record.getTelemetryType(),
                fingerprint,
                record.getId(),
                processedAt)) {
            record.markSkipped(fingerprint, "Duplicate telemetry detected within deduplication window", processedAt);
            return;
        }

        if (!normalizedMetricRepository.existsByRawMetricId(raw.getId())) {
            normalizedMetricRepository.save(normalized);
        }
        record.markProcessed(fingerprint, processedAt);
    }

    private void processSpanRecord(
            TelemetryProcessingRecord record,
            TelemetryEnrichmentService.EnrichedApplicationContext context,
            Instant processedAt
    ) {
        TelemetrySpan raw = rawSpanRepository.findByIdWithTrace(record.getSourceRecordId())
                .orElseThrow(() -> new TelemetryRejectionException("Raw telemetry span record not found"));

        ensureOwnershipMatch(record, raw.getOrganizationId(), raw.getApplicationId());
        NormalizedTrace normalized = traceNormalizationService.normalize(record, raw, context, processedAt);
        String fingerprint = deduplicationService.computeSpanFingerprint(raw, normalized);

        if (deduplicationService.isDuplicateWithinWindow(
                context.applicationId(),
                record.getTelemetryType(),
                fingerprint,
                record.getId(),
                processedAt)) {
            record.markSkipped(fingerprint, "Duplicate telemetry detected within deduplication window", processedAt);
            return;
        }

        if (!normalizedTraceRepository.existsByRawSpanId(raw.getId())) {
            normalizedTraceRepository.save(normalized);
        }
        record.markProcessed(fingerprint, processedAt);
    }

    private void markTerminalOutcome(UUID processingRecordId, ProcessingStatus outcome, String reason) {
        Instant completedAt = Instant.now();
        requiresNewTx.executeWithoutResult(status ->
                processingRecordRepository.findById(processingRecordId).ifPresent(record -> {
                    if (outcome == ProcessingStatus.REJECTED) {
                        record.markRejected(reason, completedAt);
                    } else if (outcome == ProcessingStatus.FAILED) {
                        record.markFailed(reason, completedAt);
                    }
                    processingRecordRepository.save(record);
                })
        );
    }

    private static void ensureOwnershipMatch(
            TelemetryProcessingRecord record,
            UUID rawOrgId,
            UUID rawAppId
    ) {
        if (!record.getOrganizationId().equals(rawOrgId) || !record.getApplicationId().equals(rawAppId)) {
            throw new TelemetryRejectionException("Raw telemetry ownership does not match processing record tenant");
        }
    }
}
