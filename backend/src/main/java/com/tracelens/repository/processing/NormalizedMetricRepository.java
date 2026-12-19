package com.tracelens.repository.processing;

import com.tracelens.entity.processing.NormalizedMetric;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface NormalizedMetricRepository extends JpaRepository<NormalizedMetric, UUID> {

    Optional<NormalizedMetric> findByProcessingRecordIdAndOrganizationId(UUID processingRecordId, UUID organizationId);

    boolean existsByRawMetricId(UUID rawMetricId);
}
