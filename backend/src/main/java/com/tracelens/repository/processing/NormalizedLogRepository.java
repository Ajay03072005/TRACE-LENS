package com.tracelens.repository.processing;

import com.tracelens.entity.processing.NormalizedLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface NormalizedLogRepository extends JpaRepository<NormalizedLog, UUID> {

    Optional<NormalizedLog> findByProcessingRecordIdAndOrganizationId(UUID processingRecordId, UUID organizationId);

    boolean existsByRawLogId(UUID rawLogId);
}
