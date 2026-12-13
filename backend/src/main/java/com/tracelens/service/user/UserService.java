package com.tracelens.service.user;

import com.tracelens.commons.exception.BadRequestException;
import com.tracelens.commons.exception.ResourceNotFoundException;
import com.tracelens.commons.util.PaginationUtils;
import com.tracelens.entity.auth.Role;
import com.tracelens.entity.auth.RoleName;
import com.tracelens.entity.user.AccountStatus;
import com.tracelens.entity.user.User;
import com.tracelens.repository.auth.RoleRepository;
import com.tracelens.repository.user.UserRepository;
import com.tracelens.request.user.ChangePasswordRequest;
import com.tracelens.request.user.UpdateProfileRequest;
import com.tracelens.request.user.UpdateUserRoleRequest;
import com.tracelens.request.user.UpdateUserStatusRequest;
import com.tracelens.response.PagedResponse;
import com.tracelens.response.user.UserResponse;
import com.tracelens.security.principal.OrganizationAccessValidator;
import com.tracelens.service.auth.RefreshTokenService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Organization-isolated user profile and administrative management service.
 */
@Service
public class UserService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final OrganizationAccessValidator organizationAccessValidator;
    private final RefreshTokenService refreshTokenService;

    public UserService(
            UserRepository userRepository,
            RoleRepository roleRepository,
            PasswordEncoder passwordEncoder,
            OrganizationAccessValidator organizationAccessValidator,
            RefreshTokenService refreshTokenService
    ) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.organizationAccessValidator = organizationAccessValidator;
        this.refreshTokenService = refreshTokenService;
    }

    @Transactional(readOnly = true)
    public UserResponse getCurrentUser() {
        User user = loadUserOrThrow(organizationAccessValidator.currentUserId());
        return UserResponse.from(user);
    }

    @Transactional
    public UserResponse updateCurrentProfile(UpdateProfileRequest request) {
        User user = loadUserOrThrow(organizationAccessValidator.currentUserId());
        user.setFullName(request.fullName().trim());
        return UserResponse.from(userRepository.save(user));
    }

    @Transactional
    public void changePassword(ChangePasswordRequest request) {
        User user = loadUserOrThrow(organizationAccessValidator.currentUserId());
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new BadRequestException("Current password is incorrect");
        }
        if (passwordEncoder.matches(request.newPassword(), user.getPasswordHash())) {
            throw new BadRequestException("New password must differ from your current password");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        refreshTokenService.revokeAllForUser(user.getId());
    }

    @Transactional(readOnly = true)
    public PagedResponse<UserResponse> listOrganizationUsers(Integer page, Integer size) {
        UUID organizationId = organizationAccessValidator.currentOrganizationId();
        Pageable pageable = PaginationUtils.toPageable(page, size, Sort.by("createdAt").descending());
        Page<UserResponse> mapped = userRepository.findAllByOrganizationId(organizationId, pageable)
                .map(UserResponse::from);
        return PagedResponse.from(mapped);
    }

    @Transactional(readOnly = true)
    public UserResponse getOrganizationUser(UUID targetUserId) {
        User target = loadOrganizationScopedUser(targetUserId);
        return UserResponse.from(target);
    }

    @Transactional
    public UserResponse updateUserRole(UUID targetUserId, UpdateUserRoleRequest request) {
        User target = loadOrganizationScopedUser(targetUserId);
        RoleName currentRole = target.getPrimaryRole();
        RoleName nextRole = request.role();

        if (currentRole == RoleName.ADMIN && nextRole != RoleName.ADMIN && target.getAccountStatus() == AccountStatus.ACTIVE) {
            ensureRemainingActiveAdmin(target.getOrganization().getId(),
                    "Organization must retain at least one active administrator");
        }

        Role role = roleRepository.findByName(nextRole)
                .orElseThrow(() -> new ResourceNotFoundException("Role", nextRole));
        target.assignSingleRole(role);
        return UserResponse.from(userRepository.save(target));
    }

    @Transactional
    public UserResponse updateUserStatus(UUID targetUserId, UpdateUserStatusRequest request) {
        User target = loadOrganizationScopedUser(targetUserId);
        UUID actorId = organizationAccessValidator.currentUserId();
        AccountStatus nextStatus = request.status();

        if (target.getId().equals(actorId) && nextStatus == AccountStatus.DISABLED) {
            throw new BadRequestException("Administrators cannot deactivate their own account");
        }

        if (target.getPrimaryRole() == RoleName.ADMIN
                && target.getAccountStatus() == AccountStatus.ACTIVE
                && nextStatus == AccountStatus.DISABLED) {
            ensureRemainingActiveAdmin(target.getOrganization().getId(),
                    "Organization must retain at least one active administrator");
        }

        target.setAccountStatus(nextStatus);
        User saved = userRepository.save(target);
        if (nextStatus == AccountStatus.DISABLED) {
            refreshTokenService.revokeAllForUser(saved.getId());
        }
        return UserResponse.from(saved);
    }

    private User loadOrganizationScopedUser(UUID targetUserId) {
        User target = loadUserOrThrow(targetUserId);
        organizationAccessValidator.requireSameOrganization(target.getOrganization().getId());
        return target;
    }

    private User loadUserOrThrow(UUID userId) {
        return userRepository.findWithDetailsById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", userId));
    }

    private void ensureRemainingActiveAdmin(UUID organizationId, String message) {
        long activeAdmins = userRepository.countByOrganizationIdAndStatusAndRole(
                organizationId, AccountStatus.ACTIVE, RoleName.ADMIN);
        if (activeAdmins <= 1) {
            throw new BadRequestException(message);
        }
    }
}
