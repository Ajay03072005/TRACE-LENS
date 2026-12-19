package com.tracelens.repository.application;

import com.tracelens.entity.application.Application;
import com.tracelens.entity.application.ApplicationStatus;
import com.tracelens.entity.application.EnvironmentType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface ApplicationRepository extends JpaRepository<Application, UUID>, JpaSpecificationExecutor<Application> {

    @EntityGraph(attributePaths = {"organization"})
    Optional<Application> findByIdAndOrganizationId(UUID id, UUID organizationId);

    @Modifying
    @Query("UPDATE Application a SET a.lastIngestedAt = :ingestedAt WHERE a.id = :applicationId")
    int updateLastIngestedAt(@Param("applicationId") UUID applicationId, @Param("ingestedAt") Instant ingestedAt);

    boolean existsByOrganizationIdAndNameIgnoreCaseAndEnvironmentAndStatusNot(
            UUID organizationId,
            String name,
            EnvironmentType environment,
            ApplicationStatus excludedStatus
    );

    boolean existsByOrganizationIdAndNameIgnoreCaseAndEnvironmentAndStatusNotAndIdNot(
            UUID organizationId,
            String name,
            EnvironmentType environment,
            ApplicationStatus excludedStatus,
            UUID excludedId
    );
}
