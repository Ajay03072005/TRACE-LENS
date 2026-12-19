package com.tracelens.repository.processing;

import com.tracelens.entity.processing.NormalizedTrace;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface NormalizedTraceRepository extends JpaRepository<NormalizedTrace, UUID> {

    Optional<NormalizedTrace> findByProcessingRecordIdAndOrganizationId(UUID processingRecordId, UUID organizationId);

    boolean existsByRawSpanId(UUID rawSpanId);
}
