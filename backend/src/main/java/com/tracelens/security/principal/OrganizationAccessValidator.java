package com.tracelens.security.principal;

import com.tracelens.commons.exception.ForbiddenException;
import com.tracelens.commons.exception.UnauthorizedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Reusable multi-tenant isolation helper enforcing that callers access only their own organization's resources.
 */
@Component("orgAccess")
public class OrganizationAccessValidator {

    public UserPrincipal currentPrincipal() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof UserPrincipal principal)) {
            throw new UnauthorizedException("Authentication required");
        }
        return principal;
    }

    public UUID currentUserId() {
        return currentPrincipal().getUserId();
    }

    public UUID currentOrganizationId() {
        return currentPrincipal().getOrganizationId();
    }

    public boolean canAccessOrganization(UUID resourceOrganizationId) {
        if (resourceOrganizationId == null) {
            return false;
        }
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof UserPrincipal principal)) {
            return false;
        }
        return resourceOrganizationId.equals(principal.getOrganizationId());
    }

    public void requireSameOrganization(UUID resourceOrganizationId) {
        UUID activeOrgId = currentOrganizationId();
        if (resourceOrganizationId == null || !resourceOrganizationId.equals(activeOrgId)) {
            throw new ForbiddenException("Cross-organization access denied");
        }
    }
}
