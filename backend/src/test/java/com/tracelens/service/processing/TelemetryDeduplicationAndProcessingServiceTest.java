package com.tracelens.service.processing;

import com.tracelens.commons.config.ProcessingProperties;
import com.tracelens.entity.application.Application;
import com.tracelens.entity.application.ApplicationStatus;
import com.tracelens.entity.application.ApplicationType;
import com.tracelens.entity.application.EnvironmentType;
import com.tracelens.entity.auth.Organization;
import com.tracelens.entity.processing.NormalizedLog;
import com.tracelens.entity.processing.ProcessingStatus;
import com.tracelens.entity.processing.TelemetryProcessingRecord;
import com.tracelens.entity.processing.TelemetryType;
import com.tracelens.entity.telemetry.LogLevel;
import com.tracelens.entity.telemetry.TelemetryLog;
import com.tracelens.repository.application.ApplicationRepository;
import com.tracelens.repository.processing.NormalizedLogRepository;
import com.tracelens.repository.processing.NormalizedMetricRepository;
import com.tracelens.repository.processing.NormalizedTraceRepository;
import com.tracelens.repository.processing.TelemetryProcessingRecordRepository;
import com.tracelens.repository.telemetry.TelemetryLogRepository;
import com.tracelens.repository.telemetry.TelemetryMetricRepository;
import com.tracelens.repository.telemetry.TelemetrySpanRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.lang.reflect.Field;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TelemetryDeduplicationAndProcessingServiceTest {

    @Mock
    private TelemetryProcessingRecordRepository processingRecordRepository;
    @Mock
    private TelemetryLogRepository rawLogRepository;
    @Mock
    private TelemetryMetricRepository rawMetricRepository;
    @Mock
    private TelemetrySpanRepository rawSpanRepository;
    @Mock
    private NormalizedLogRepository normalizedLogRepository;
    @Mock
    private NormalizedMetricRepository normalizedMetricRepository;
    @Mock
    private NormalizedTraceRepository normalizedTraceRepository;
    @Mock
    private ApplicationRepository applicationRepository;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private PlatformTransactionManager transactionManager;

    private TelemetryDeduplicationService deduplicationService;
    private TelemetryProcessingService processingService;
    private UUID orgId;
    private UUID appId;
    private Application application;

    @BeforeEach
    void setUp() throws Exception {
        ProcessingProperties properties = ProcessingProperties.defaults();
        TelemetryValidationService validationService = new TelemetryValidationService(properties);
        TelemetryEnrichmentService enrichmentService = new TelemetryEnrichmentService(applicationRepository);
        LogNormalizationService logNorm = new LogNormalizationService(validationService, enrichmentService);
        MetricNormalizationService metricNorm = new MetricNormalizationService(validationService, enrichmentService);
        TraceNormalizationService traceNorm = new TraceNormalizationService(validationService, enrichmentService);
        deduplicationService = new TelemetryDeduplicationService(processingRecordRepository, properties);

        lenient().when(transactionManager.getTransaction(any())).thenAnswer(inv -> new SimpleTransactionStatus());

        processingService = new TelemetryProcessingService(
                processingRecordRepository,
                rawLogRepository,
                rawMetricRepository,
                rawSpanRepository,
                normalizedLogRepository,
                normalizedMetricRepository,
                normalizedTraceRepository,
                logNorm,
                metricNorm,
                traceNorm,
                enrichmentService,
                deduplicationService,
                properties,
                eventPublisher,
                transactionManager
        );

        orgId = UUID.randomUUID();
        appId = UUID.randomUUID();
        Organization org = new Organization("Acme Corp");
        setField(org, "id", orgId);
        application = new Application(
                org, "checkout-api", "Core API", ApplicationType.BACKEND_SERVICE,
                "Java 17", null, EnvironmentType.PRODUCTION, ApplicationStatus.ACTIVE);
        setField(application, "id", appId);
    }

    @Test
    void processesValidLogThroughLifecycleTransitions() throws Exception {
        UUID rawId = UUID.randomUUID();
        UUID recId = UUID.randomUUID();
        Instant ts = Instant.parse("2026-12-19T12:00:00Z");

        TelemetryLog rawLog = new TelemetryLog(
                appId, orgId, ts, LogLevel.ERROR, "Connection refused",
                "com.acme.Client", "checkout-api", EnvironmentType.PRODUCTION, "tr1", "sp1",
                Map.of("attempt", 1));
        setField(rawLog, "id", rawId);

        TelemetryProcessingRecord record = new TelemetryProcessingRecord(orgId, appId, TelemetryType.LOG, rawId);
        record.markPending();
        record.markProcessing(Instant.now());
        setField(record, "id", recId);

        when(processingRecordRepository.claimForProcessing(eq(recId), any(), eq(3))).thenReturn(1);
        when(processingRecordRepository.findById(recId)).thenReturn(Optional.of(record));
        when(applicationRepository.findByIdAndOrganizationId(appId, orgId)).thenReturn(Optional.of(application));
        when(rawLogRepository.findById(rawId)).thenReturn(Optional.of(rawLog));
        when(processingRecordRepository.existsRecentProcessedDuplicate(
                eq(appId), eq(TelemetryType.LOG), any(), any(), eq(recId))).thenReturn(false);
        when(normalizedLogRepository.existsByRawLogId(rawId)).thenReturn(false);

        boolean claimed = processingService.processRecord(recId);

        assertThat(claimed).isTrue();
        assertThat(record.getStatus()).isEqualTo(ProcessingStatus.PROCESSED);
        assertThat(record.getFingerprintHash()).hasSize(64);
        assertThat(record.getCompletedAt()).isNotNull();
        verify(normalizedLogRepository).save(any(NormalizedLog.class));
        verify(processingRecordRepository).save(record);
    }

    @Test
    void detectsDuplicatesDeterministicallyWithoutDeletingRepeatedLogsAtDifferentTimestamps() throws Exception {
        Instant ts1 = Instant.parse("2026-12-19T12:00:00Z");
        Instant ts2 = Instant.parse("2026-12-19T12:00:05Z");

        TelemetryLog log1 = new TelemetryLog(
                appId, orgId, ts1, LogLevel.WARN, "Cache miss for sku=42",
                "com.acme.Cache", "checkout-api", EnvironmentType.PRODUCTION, null, null, null);
        TelemetryLog log2 = new TelemetryLog(
                appId, orgId, ts2, LogLevel.WARN, "Cache miss for sku=42",
                "com.acme.Cache", "checkout-api", EnvironmentType.PRODUCTION, null, null, null);

        NormalizedLog norm1 = createNormStub(log1, ts1);
        NormalizedLog norm2 = createNormStub(log2, ts2);

        String fp1 = deduplicationService.computeLogFingerprint(log1, norm1);
        String fp1Replay = deduplicationService.computeLogFingerprint(log1, norm1);
        String fp2DifferentTime = deduplicationService.computeLogFingerprint(log2, norm2);

        assertThat(fp1).isEqualTo(fp1Replay);
        assertThat(fp1).isNotEqualTo(fp2DifferentTime);

        UUID rawId = UUID.randomUUID();
        UUID recId = UUID.randomUUID();
        setField(log1, "id", rawId);
        TelemetryProcessingRecord record = new TelemetryProcessingRecord(orgId, appId, TelemetryType.LOG, rawId);
        record.markProcessing(ts1);
        setField(record, "id", recId);

        when(processingRecordRepository.claimForProcessing(eq(recId), any(), eq(3))).thenReturn(1);
        when(processingRecordRepository.findById(recId)).thenReturn(Optional.of(record));
        when(applicationRepository.findByIdAndOrganizationId(appId, orgId)).thenReturn(Optional.of(application));
        when(rawLogRepository.findById(rawId)).thenReturn(Optional.of(log1));
        when(processingRecordRepository.existsRecentProcessedDuplicate(
                eq(appId), eq(TelemetryType.LOG), eq(fp1), any(), eq(recId))).thenReturn(true);

        processingService.processRecord(recId);

        assertThat(record.getStatus()).isEqualTo(ProcessingStatus.SKIPPED);
        assertThat(record.getErrorReason()).contains("Duplicate");
        verify(normalizedLogRepository, never()).save(any());
        verify(rawLogRepository, never()).delete(any());
    }

    @Test
    void marksRejectedForInvalidTelemetryAndRetriesTransientFailureSafely() throws Exception {
        UUID rawId = UUID.randomUUID();
        UUID recId = UUID.randomUUID();
        TelemetryLog invalidLog = new TelemetryLog(
                appId, orgId, Instant.now(), LogLevel.INFO, "   ",
                "com.acme.Log", "checkout-api", EnvironmentType.PRODUCTION, null, null, null);
        setField(invalidLog, "id", rawId);

        TelemetryProcessingRecord rejectedRecord = new TelemetryProcessingRecord(orgId, appId, TelemetryType.LOG, rawId);
        rejectedRecord.markProcessing(Instant.now());
        setField(rejectedRecord, "id", recId);

        when(processingRecordRepository.claimForProcessing(eq(recId), any(), eq(3))).thenReturn(1);
        when(processingRecordRepository.findById(recId)).thenReturn(Optional.of(rejectedRecord));
        when(applicationRepository.findByIdAndOrganizationId(appId, orgId)).thenReturn(Optional.of(application));
        when(rawLogRepository.findById(rawId)).thenReturn(Optional.of(invalidLog));

        processingService.processRecord(recId);

        assertThat(rejectedRecord.getStatus()).isEqualTo(ProcessingStatus.REJECTED);
        assertThat(rejectedRecord.getErrorReason()).contains("must not be blank");
        verify(rawLogRepository, never()).delete(any());

        // Transient runtime failure marks FAILED and increments retryCount cleanly
        UUID failedRecId = UUID.randomUUID();
        TelemetryProcessingRecord failedRecord = new TelemetryProcessingRecord(orgId, appId, TelemetryType.LOG, rawId);
        failedRecord.markProcessing(Instant.now());
        setField(failedRecord, "id", failedRecId);

        when(processingRecordRepository.claimForProcessing(eq(failedRecId), any(), eq(3))).thenReturn(1);
        when(processingRecordRepository.findById(failedRecId)).thenReturn(Optional.of(failedRecord));
        when(applicationRepository.findByIdAndOrganizationId(appId, orgId))
                .thenThrow(new IllegalStateException("Simulated transient DB pool exhaustion"));

        processingService.processRecord(failedRecId);

        assertThat(failedRecord.getStatus()).isEqualTo(ProcessingStatus.FAILED);
        assertThat(failedRecord.getRetryCount()).isEqualTo(1);
        assertThat(failedRecord.getErrorReason()).contains("IllegalStateException");
    }

    @Test
    void preventsConcurrentDuplicateProcessingViaAtomicClaim() throws Exception {
        UUID rawId = UUID.randomUUID();
        UUID recId = UUID.randomUUID();
        Instant ts = Instant.parse("2026-12-19T12:00:00Z");

        TelemetryLog rawLog = new TelemetryLog(
                appId, orgId, ts, LogLevel.INFO, "Order created",
                "com.acme.Order", "checkout-api", EnvironmentType.PRODUCTION, null, null, null);
        setField(rawLog, "id", rawId);

        TelemetryProcessingRecord record = new TelemetryProcessingRecord(orgId, appId, TelemetryType.LOG, rawId);
        record.markProcessing(ts);
        setField(record, "id", recId);

        AtomicInteger claimCounter = new AtomicInteger(0);
        when(processingRecordRepository.claimForProcessing(eq(recId), any(), anyInt()))
                .thenAnswer(inv -> claimCounter.getAndIncrement() == 0 ? 1 : 0);
        lenient().when(processingRecordRepository.findById(recId)).thenReturn(Optional.of(record));
        lenient().when(applicationRepository.findByIdAndOrganizationId(appId, orgId)).thenReturn(Optional.of(application));
        lenient().when(rawLogRepository.findById(rawId)).thenReturn(Optional.of(rawLog));
        lenient().when(processingRecordRepository.existsRecentProcessedDuplicate(any(), any(), any(), any(), any()))
                .thenReturn(false);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Boolean> task = () -> processingService.processRecord(recId);
            List<Future<Boolean>> futures = pool.invokeAll(List.of(task, task));
            int winners = (futures.get(0).get() ? 1 : 0) + (futures.get(1).get() ? 1 : 0);
            assertThat(winners).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    private NormalizedLog createNormStub(TelemetryLog raw, Instant ts) {
        return new NormalizedLog(
                UUID.randomUUID(),
                UUID.randomUUID(),
                orgId,
                appId,
                "checkout-api",
                raw.getLevel().name(),
                raw.getLevel(),
                ts,
                ts,
                raw.getServiceName(),
                "checkout-api",
                raw.getEnvironment(),
                raw.getLoggerName(),
                raw.getLoggerName(),
                raw.getTraceId(),
                raw.getSpanId(),
                raw.getMessage(),
                Map.of(),
                "REST_API",
                ts
        );
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}
