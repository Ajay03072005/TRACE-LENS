package com.tracelens.repository.application;

import com.tracelens.entity.application.Integration;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface IntegrationRepository extends JpaRepository<Integration, UUID> {

    Page<Integration> findAllByApplicationIdAndOrganizationId(
            UUID applicationId,
            UUID organizationId,
            Pageable pageable
    );

    List<Integration> findAllByApplicationIdAndOrganizationIdOrderByCreatedAtDesc(
            UUID applicationId,
            UUID organizationId
    );

    Optional<Integration> findByIdAndApplicationIdAndOrganizationId(
            UUID id,
            UUID applicationId,
            UUID organizationId
    );

    boolean existsByApplicationId(UUID applicationId);

    boolean existsByApplicationIdAndIntegrationNameIgnoreCase(UUID applicationId, String integrationName);

    boolean existsByApplicationIdAndIntegrationNameIgnoreCaseAndIdNot(
            UUID applicationId,
            String integrationName,
            UUID excludedId
    );
}
