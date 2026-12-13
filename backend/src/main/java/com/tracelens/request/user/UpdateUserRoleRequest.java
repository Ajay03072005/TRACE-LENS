package com.tracelens.request.user;

import com.tracelens.entity.auth.RoleName;
import jakarta.validation.constraints.NotNull;

public record UpdateUserRoleRequest(
        @NotNull(message = "Role is required")
        RoleName role
) {
}
