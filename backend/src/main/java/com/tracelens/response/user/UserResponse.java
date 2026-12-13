package com.tracelens.response.user;

import com.tracelens.entity.auth.RoleName;
import com.tracelens.entity.user.AccountStatus;
import com.tracelens.entity.user.User;

import java.time.Instant;
import java.util.UUID;

public record UserResponse(
        UUID id,
        String fullName,
        String email,
        RoleName role,
        AccountStatus accountStatus,
        UUID organizationId,
        String organizationName,
        Instant createdAt,
        Instant updatedAt
) {

    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getPrimaryRole(),
                user.getAccountStatus(),
                user.getOrganization().getId(),
                user.getOrganization().getName(),
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }
}
