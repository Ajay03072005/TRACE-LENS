package com.tracelens.service.processing;

import com.tracelens.commons.exception.ResourceNotFoundException;
import com.tracelens.entity.processing.ProcessingStatus;
import com.tracelens.entity.processing.TelemetryProcessingRecord;
import com.tracelens.entity.processing.TelemetryType;
import com.tracelens.repository.application.ApplicationRepository;
import com.tracelens.repository.processing.NormalizedLogRepository;
import com.tracelens.repository.processing.NormalizedMetricRepository;
import com.tracelens.repository.processing.NormalizedTraceRepository;
import com.tracelens.repository.processing.TelemetryProcessingRecordRepository;
import com.tracelens.response.PagedResponse;
import com.tracelens.response.processing.ProcessingErrorResponse;
import com.tracelens.response.processing.ProcessingRecordResponse;
import com.tracelens.response.processing.ProcessingStatusDetailResponse;
import com.tracelens.response.processing.ProcessingSummaryResponse;
import com.tracelens.security.principal.OrganizationAccessValidator;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Tenant-isolated read service powering telemetry processing monitoring APIs.
 */
@Service
public class ProcessingQueryService {

    private static final Set<ProcessingStatus> ERROR_STATUSES = Set.of(
            ProcessingStatus.FAILED,
            ProcessingStatus.REJECTED,
            ProcessingStatus.SKIPPED
    );

    private final TelemetryProcessingRecordRepository processingRecordRepository;
    private final NormalizedLogRepository normalizedLogRepository;
    private final NormalizedMetricRepository normalizedMetricRepository;
    private final NormalizedTraceRepository normalizedTraceRepository;
    private final ApplicationRepository applicationRepository;
    private final OrganizationAccessValidator orgAccess;

    public ProcessingQueryService(
            TelemetryProcessingRecordRepository processingRecordRepository,
            NormalizedLogRepository normalizedLogRepository,
            NormalizedMetricRepository normalizedMetricRepository,
            NormalizedTraceRepository normalizedTraceRepository,
            ApplicationRepository applicationRepository,
            OrganizationAccessValidator orgAccess
    ) {
        this.processingRecordRepository = processingRecordRepository;
        this.normalizedLogRepository = normalizedLogRepository;
        this.normalizedMetricRepository = normalizedMetricRepository;
        this.normalizedTraceRepository = normalizedTraceRepository;
        this.applicationRepository = applicationRepository;
        this.orgAccess = orgAccess;
    }

    @Transactional(readOnly = true)
    public ProcessingStatusDetailResponse getProcessingStatus(UUID processingRecordId) {
        UUID orgId = orgAccess.currentOrganizationId();
        TelemetryProcessingRecord record = processingRecordRepository
                .findByIdAndOrganizationId(processingRecordId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Processing record", processingRecordId));

        ProcessingStatusDetailResponse.NormalizedLogSummary logSummary = null;
        ProcessingStatusDetailResponse.NormalizedMetricSummary metricSummary = null;
        ProcessingStatusDetailResponse.NormalizedTraceSummary traceSummary = null;

        if (record.getStatus() == ProcessingStatus.PROCESSED) {
            switch (record.getTelemetryType()) {
                case LOG -> logSummary = normalizedLogRepository
                        .findByProcessingRecordIdAndOrganizationId(record.getId(), orgId)
                        .map(ProcessingStatusDetailResponse.NormalizedLogSummary::from)
                        .orElse(null);
                case METRIC -> metricSummary = normalizedMetricRepository
                        .findByProcessingRecordIdAndOrganizationId(record.getId(), orgId)
                        .map(ProcessingStatusDetailResponse.NormalizedMetricSummary::from)
                        .orElse(null);
                case TRACE, SPAN -> traceSummary = normalizedTraceRepository
                        .findByProcessingRecordIdAndOrganizationId(record.getId(), orgId)
                        .map(ProcessingStatusDetailResponse.NormalizedTraceSummary::from)
                        .orElse(null);
            }
        }

        return new ProcessingStatusDetailResponse(
                ProcessingRecordResponse.from(record),
                logSummary,
                metricSummary,
                traceSummary
        );
    }

    @Transactional(readOnly = true)
    public ProcessingSummaryResponse getSummary(UUID applicationId) {
        UUID orgId = orgAccess.currentOrganizationId();
        verifyApplicationOwnershipIfProvided(applicationId, orgId);

        List<TelemetryProcessingRecordRepository.StatusCountView> statusViews = applicationId == null
                ? processingRecordRepository.countByStatusForOrganization(orgId)
                : processingRecordRepository.countByStatusForApplication(orgId, applicationId);

        List<TelemetryProcessingRecordRepository.TelemetryTypeCountView> typeViews = applicationId == null
                ? processingRecordRepository.countByTypeForOrganization(orgId)
                : processingRecordRepository.countByTypeForApplication(orgId, applicationId);

        Double avgDurationMs = applicationId == null
                ? processingRecordRepository.averageDurationForOrganization(orgId)
                : processingRecordRepository.averageDurationForApplication(orgId, applicationId);

        Map<ProcessingStatus, Long> statusCounts = new EnumMap<>(ProcessingStatus.class);
        for (ProcessingStatus s : ProcessingStatus.values()) {
            statusCounts.put(s, 0L);
        }
        long total = 0L;
        for (TelemetryProcessingRecordRepository.StatusCountView view : statusViews) {
            statusCounts.put(view.getStatus(), view.getTotal());
            total += view.getTotal();
        }

        Map<TelemetryType, Long> typeCounts = new EnumMap<>(TelemetryType.class);
        for (TelemetryType t : TelemetryType.values()) {
            typeCounts.put(t, 0L);
        }
        for (TelemetryProcessingRecordRepository.TelemetryTypeCountView view : typeViews) {
            typeCounts.put(view.getTelemetryType(), view.getTotal());
        }

        return new ProcessingSummaryResponse(
                orgId,
                applicationId,
                total,
                statusCounts,
                typeCounts,
                avgDurationMs
        );
    }

    @Transactional(readOnly = true)
    public PagedResponse<ProcessingRecordResponse> getRecords(
            UUID applicationId,
            TelemetryType telemetryType,
            ProcessingStatus status,
            Pageable pageable
    ) {
        UUID orgId = orgAccess.currentOrganizationId();
        verifyApplicationOwnershipIfProvided(applicationId, orgId);

        Specification<TelemetryProcessingRecord> spec = buildFilterSpec(orgId, applicationId, telemetryType, status, null);
        Page<ProcessingRecordResponse> page = processingRecordRepository.findAll(spec, pageable)
                .map(ProcessingRecordResponse::from);
        return PagedResponse.from(page);
    }

    @Transactional(readOnly = true)
    public PagedResponse<ProcessingErrorResponse> getErrors(
            UUID applicationId,
            TelemetryType telemetryType,
            ProcessingStatus status,
            Pageable pageable
    ) {
        UUID orgId = orgAccess.currentOrganizationId();
        verifyApplicationOwnershipIfProvided(applicationId, orgId);

        Set<ProcessingStatus> allowedErrorStatuses = status != null && ERROR_STATUSES.contains(status)
                ? Set.of(status)
                : ERROR_STATUSES;

        Specification<TelemetryProcessingRecord> spec = buildFilterSpec(
                orgId, applicationId, telemetryType, null, allowedErrorStatuses);
        Page<ProcessingErrorResponse> page = processingRecordRepository.findAll(spec, pageable)
                .map(ProcessingErrorResponse::from);
        return PagedResponse.from(page);
    }

    private void verifyApplicationOwnershipIfProvided(UUID applicationId, UUID orgId) {
        if (applicationId == null) {
            return;
        }
        applicationRepository.findByIdAndOrganizationId(applicationId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Application", applicationId));
    }

    private static Specification<TelemetryProcessingRecord> buildFilterSpec(
            UUID organizationId,
            UUID applicationId,
            TelemetryType telemetryType,
            ProcessingStatus exactStatus,
            Set<ProcessingStatus> inStatuses
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("organizationId"), organizationId));
            if (applicationId != null) {
                predicates.add(cb.equal(root.get("applicationId"), applicationId));
            }
            if (telemetryType != null) {
                predicates.add(cb.equal(root.get("telemetryType"), telemetryType));
            }
            if (exactStatus != null) {
                predicates.add(cb.equal(root.get("status"), exactStatus));
            }
            if (inStatuses != null && !inStatuses.isEmpty()) {
                predicates.add(root.get("status").in(inStatuses));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
