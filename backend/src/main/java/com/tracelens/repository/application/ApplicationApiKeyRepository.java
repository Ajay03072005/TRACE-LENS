package com.tracelens.repository.application;

import com.tracelens.entity.application.ApplicationApiKey;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ApplicationApiKeyRepository extends JpaRepository<ApplicationApiKey, UUID> {

    List<ApplicationApiKey> findAllByApplicationIdAndOrganizationIdOrderByCreatedAtDesc(
            UUID applicationId,
            UUID organizationId
    );

    Optional<ApplicationApiKey> findByIdAndApplicationIdAndOrganizationId(
            UUID id,
            UUID applicationId,
            UUID organizationId
    );

    @EntityGraph(attributePaths = {"application", "organization"})
    Optional<ApplicationApiKey> findByKeyHash(String keyHash);

    boolean existsByApplicationId(UUID applicationId);

    @Modifying
    @Query("""
            UPDATE ApplicationApiKey k
            SET k.revokedAt = :revokedAt, k.keyStatus = com.tracelens.entity.application.ApiKeyStatus.REVOKED
            WHERE k.application.id = :applicationId
              AND k.organization.id = :organizationId
              AND k.revokedAt IS NULL
            """)
    int revokeAllActiveByApplicationIdAndOrganizationId(
            @Param("applicationId") UUID applicationId,
            @Param("organizationId") UUID organizationId,
            @Param("revokedAt") Instant revokedAt
    );
}
