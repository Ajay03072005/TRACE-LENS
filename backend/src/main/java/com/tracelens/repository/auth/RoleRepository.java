package com.tracelens.repository.auth;

import com.tracelens.entity.auth.Role;
import com.tracelens.entity.auth.RoleName;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface RoleRepository extends JpaRepository<Role, UUID> {

    Optional<Role> findByName(RoleName name);
}
