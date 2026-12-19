package com.tracelens.repository.processing;

import com.tracelens.entity.processing.ProcessingStatus;
import com.tracelens.entity.processing.TelemetryProcessingRecord;
import com.tracelens.entity.processing.TelemetryType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TelemetryProcessingRecordRepository
        extends JpaRepository<TelemetryProcessingRecord, UUID>,
        JpaSpecificationExecutor<TelemetryProcessingRecord> {

    Optional<TelemetryProcessingRecord> findByIdAndOrganizationId(UUID id, UUID organizationId);

    Optional<TelemetryProcessingRecord> findByTelemetryTypeAndSourceRecordId(
            TelemetryType telemetryType,
            UUID sourceRecordId
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE TelemetryProcessingRecord r
               SET r.status = com.tracelens.entity.processing.ProcessingStatus.PROCESSING,
                   r.startedAt = :startedAt,
                   r.completedAt = null,
                   r.processingDurationMs = null,
                   r.updatedAt = :startedAt,
                   r.version = r.version + 1
             WHERE r.id = :id
               AND (
                   r.status IN (
                       com.tracelens.entity.processing.ProcessingStatus.RECEIVED,
                       com.tracelens.entity.processing.ProcessingStatus.PENDING
                   )
                   OR (r.status = com.tracelens.entity.processing.ProcessingStatus.FAILED AND r.retryCount < :maxRetries)
               )
            """)
    int claimForProcessing(
            @Param("id") UUID id,
            @Param("startedAt") Instant startedAt,
            @Param("maxRetries") int maxRetries
    );

    @Query("""
            SELECT CASE WHEN COUNT(r) > 0 THEN true ELSE false END
              FROM TelemetryProcessingRecord r
             WHERE r.applicationId = :applicationId
               AND r.telemetryType = :telemetryType
               AND r.fingerprintHash = :fingerprintHash
               AND r.status = com.tracelens.entity.processing.ProcessingStatus.PROCESSED
               AND r.completedAt >= :windowStart
               AND r.id <> :currentRecordId
            """)
    boolean existsRecentProcessedDuplicate(
            @Param("applicationId") UUID applicationId,
            @Param("telemetryType") TelemetryType telemetryType,
            @Param("fingerprintHash") String fingerprintHash,
            @Param("windowStart") Instant windowStart,
            @Param("currentRecordId") UUID currentRecordId
    );

    @Query("""
            SELECT r.id
              FROM TelemetryProcessingRecord r
             WHERE r.status IN (
                       com.tracelens.entity.processing.ProcessingStatus.RECEIVED,
                       com.tracelens.entity.processing.ProcessingStatus.PENDING
                   )
                OR (r.status = com.tracelens.entity.processing.ProcessingStatus.FAILED AND r.retryCount < :maxRetries)
             ORDER BY r.createdAt ASC
            """)
    List<UUID> findProcessableRecordIds(@Param("maxRetries") int maxRetries, Pageable pageable);

    @Query("""
            SELECT r.status AS status, COUNT(r) AS total
              FROM TelemetryProcessingRecord r
             WHERE r.organizationId = :organizationId
             GROUP BY r.status
            """)
    List<StatusCountView> countByStatusForOrganization(@Param("organizationId") UUID organizationId);

    @Query("""
            SELECT r.status AS status, COUNT(r) AS total
              FROM TelemetryProcessingRecord r
             WHERE r.organizationId = :organizationId
               AND r.applicationId = :applicationId
             GROUP BY r.status
            """)
    List<StatusCountView> countByStatusForApplication(
            @Param("organizationId") UUID organizationId,
            @Param("applicationId") UUID applicationId
    );

    @Query("""
            SELECT r.telemetryType AS telemetryType, COUNT(r) AS total
              FROM TelemetryProcessingRecord r
             WHERE r.organizationId = :organizationId
             GROUP BY r.telemetryType
            """)
    List<TelemetryTypeCountView> countByTypeForOrganization(@Param("organizationId") UUID organizationId);

    @Query("""
            SELECT r.telemetryType AS telemetryType, COUNT(r) AS total
              FROM TelemetryProcessingRecord r
             WHERE r.organizationId = :organizationId
               AND r.applicationId = :applicationId
             GROUP BY r.telemetryType
            """)
    List<TelemetryTypeCountView> countByTypeForApplication(
            @Param("organizationId") UUID organizationId,
            @Param("applicationId") UUID applicationId
    );

    @Query("""
            SELECT AVG(r.processingDurationMs)
              FROM TelemetryProcessingRecord r
             WHERE r.organizationId = :organizationId
               AND r.processingDurationMs IS NOT NULL
            """)
    Double averageDurationForOrganization(@Param("organizationId") UUID organizationId);

    @Query("""
            SELECT AVG(r.processingDurationMs)
              FROM TelemetryProcessingRecord r
             WHERE r.organizationId = :organizationId
               AND r.applicationId = :applicationId
               AND r.processingDurationMs IS NOT NULL
            """)
    Double averageDurationForApplication(
            @Param("organizationId") UUID organizationId,
            @Param("applicationId") UUID applicationId
    );

    interface StatusCountView {
        ProcessingStatus getStatus();

        long getTotal();
    }

    interface TelemetryTypeCountView {
        TelemetryType getTelemetryType();

        long getTotal();
    }
}
