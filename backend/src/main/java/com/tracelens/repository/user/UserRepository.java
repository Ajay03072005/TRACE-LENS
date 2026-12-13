package com.tracelens.repository.user;

import com.tracelens.entity.auth.RoleName;
import com.tracelens.entity.user.AccountStatus;
import com.tracelens.entity.user.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

    boolean existsByEmailIgnoreCase(String email);

    @EntityGraph(attributePaths = {"organization", "roles"})
    Optional<User> findByEmailIgnoreCase(String email);

    @EntityGraph(attributePaths = {"organization", "roles"})
    Optional<User> findWithDetailsById(UUID id);

    @EntityGraph(attributePaths = {"organization", "roles"})
    Page<User> findAllByOrganizationId(UUID organizationId, Pageable pageable);

    @Query("""
            SELECT COUNT(DISTINCT u.id)
            FROM User u
            JOIN u.roles r
            WHERE u.organization.id = :organizationId
              AND u.accountStatus = :status
              AND r.name = :roleName
            """)
    long countByOrganizationIdAndStatusAndRole(
            @Param("organizationId") UUID organizationId,
            @Param("status") AccountStatus status,
            @Param("roleName") RoleName roleName
    );
}
