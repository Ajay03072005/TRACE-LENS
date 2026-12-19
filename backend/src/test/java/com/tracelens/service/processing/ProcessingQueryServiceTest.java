package com.tracelens.service.processing;

import com.tracelens.commons.exception.ResourceNotFoundException;
import com.tracelens.entity.application.EnvironmentType;
import com.tracelens.entity.processing.NormalizedLog;
import com.tracelens.entity.processing.ProcessingStatus;
import com.tracelens.entity.processing.TelemetryProcessingRecord;
import com.tracelens.entity.processing.TelemetryType;
import com.tracelens.entity.telemetry.LogLevel;
import com.tracelens.repository.application.ApplicationRepository;
import com.tracelens.repository.processing.NormalizedLogRepository;
import com.tracelens.repository.processing.NormalizedMetricRepository;
import com.tracelens.repository.processing.NormalizedTraceRepository;
import com.tracelens.repository.processing.TelemetryProcessingRecordRepository;
import com.tracelens.response.processing.ProcessingStatusDetailResponse;
import com.tracelens.response.processing.ProcessingSummaryResponse;
import com.tracelens.security.principal.OrganizationAccessValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Field;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProcessingQueryServiceTest {

    @Mock
    private TelemetryProcessingRecordRepository processingRecordRepository;
    @Mock
    private NormalizedLogRepository normalizedLogRepository;
    @Mock
    private NormalizedMetricRepository normalizedMetricRepository;
    @Mock
    private NormalizedTraceRepository normalizedTraceRepository;
    @Mock
    private ApplicationRepository applicationRepository;
    @Mock
    private OrganizationAccessValidator orgAccess;

    private ProcessingQueryService service;
    private UUID orgId;

    @BeforeEach
    void setUp() {
        service = new ProcessingQueryService(
                processingRecordRepository,
                normalizedLogRepository,
                normalizedMetricRepository,
                normalizedTraceRepository,
                applicationRepository,
                orgAccess
        );
        orgId = UUID.randomUUID();
        when(orgAccess.currentOrganizationId()).thenReturn(orgId);
    }

    @Test
    void enforcesOrganizationIsolationOnStatusAndSummary() throws Exception {
        UUID foreignRecordId = UUID.randomUUID();
        when(processingRecordRepository.findByIdAndOrganizationId(foreignRecordId, orgId))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getProcessingStatus(foreignRecordId))
                .isInstanceOf(ResourceNotFoundException.class);

        UUID foreignAppId = UUID.randomUUID();
        when(applicationRepository.findByIdAndOrganizationId(foreignAppId, orgId))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getSummary(foreignAppId))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void returnsDetailedNormalizedLogWhenProcessedAndSummaryCounts() throws Exception {
        UUID appId = UUID.randomUUID();
        UUID recordId = UUID.randomUUID();
        UUID rawId = UUID.randomUUID();
        Instant now = Instant.now();

        TelemetryProcessingRecord record = new TelemetryProcessingRecord(orgId, appId, TelemetryType.LOG, rawId);
        setField(record, "id", recordId);
        record.markProcessing(now);
        record.markProcessed("abc123", now.plusMillis(10));

        NormalizedLog normLog = new NormalizedLog(
                recordId, rawId, orgId, appId, "checkout-api", "SEVERE", LogLevel.ERROR,
                now, now, "Checkout API", "checkout-api", EnvironmentType.PRODUCTION,
                "com.acme.Log", "com.acme.Log", null, null, "Timeout", Map.of(), "REST_API", now
        );

        when(processingRecordRepository.findByIdAndOrganizationId(recordId, orgId))
                .thenReturn(Optional.of(record));
        when(normalizedLogRepository.findByProcessingRecordIdAndOrganizationId(recordId, orgId))
                .thenReturn(Optional.of(normLog));

        ProcessingStatusDetailResponse detail = service.getProcessingStatus(recordId);
        assertThat(detail.record().status()).isEqualTo(ProcessingStatus.PROCESSED);
        assertThat(detail.normalizedLog()).isNotNull();
        assertThat(detail.normalizedLog().normalizedLevel()).isEqualTo(LogLevel.ERROR);

        when(processingRecordRepository.countByStatusForOrganization(orgId))
                .thenReturn(List.of(statusCount(ProcessingStatus.PROCESSED, 10L)));
        when(processingRecordRepository.countByTypeForOrganization(orgId))
                .thenReturn(List.of(typeCount(TelemetryType.LOG, 10L)));
        when(processingRecordRepository.averageDurationForOrganization(orgId)).thenReturn(8.5);

        ProcessingSummaryResponse summary = service.getSummary(null);
        assertThat(summary.totalRecords()).isEqualTo(10L);
        assertThat(summary.statusCounts().get(ProcessingStatus.PROCESSED)).isEqualTo(10L);
        assertThat(summary.averageProcessingDurationMs()).isEqualTo(8.5);
    }

    private static TelemetryProcessingRecordRepository.StatusCountView statusCount(
            ProcessingStatus status,
            long total
    ) {
        return new TelemetryProcessingRecordRepository.StatusCountView() {
            @Override
            public ProcessingStatus getStatus() {
                return status;
            }

            @Override
            public long getTotal() {
                return total;
            }
        };
    }

    private static TelemetryProcessingRecordRepository.TelemetryTypeCountView typeCount(
            TelemetryType type,
            long total
    ) {
        return new TelemetryProcessingRecordRepository.TelemetryTypeCountView() {
            @Override
            public TelemetryType getTelemetryType() {
                return type;
            }

            @Override
            public long getTotal() {
                return total;
            }
        };
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}
