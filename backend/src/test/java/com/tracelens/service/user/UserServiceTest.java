package com.tracelens.service.user;

import com.tracelens.commons.exception.BadRequestException;
import com.tracelens.commons.exception.ForbiddenException;
import com.tracelens.entity.auth.Organization;
import com.tracelens.entity.auth.Role;
import com.tracelens.entity.auth.RoleName;
import com.tracelens.entity.user.AccountStatus;
import com.tracelens.entity.user.User;
import com.tracelens.repository.auth.RoleRepository;
import com.tracelens.repository.user.UserRepository;
import com.tracelens.request.user.UpdateUserRoleRequest;
import com.tracelens.request.user.UpdateUserStatusRequest;
import com.tracelens.response.user.UserResponse;
import com.tracelens.security.principal.OrganizationAccessValidator;
import com.tracelens.security.principal.UserPrincipal;
import com.tracelens.service.auth.RefreshTokenService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private RefreshTokenService refreshTokenService;

    private UserService userService;
    private UUID orgAId;
    private UUID orgBId;
    private UUID adminAId;
    private User adminA;
    private User userB;

    @BeforeEach
    void setUp() {
        userService = new UserService(
                userRepository,
                roleRepository,
                new BCryptPasswordEncoder(4),
                new OrganizationAccessValidator(),
                refreshTokenService
        );

        orgAId = UUID.randomUUID();
        orgBId = UUID.randomUUID();
        adminAId = UUID.randomUUID();

        Organization orgA = new Organization("Org A");
        ReflectionTestUtils.setField(orgA, "id", orgAId);
        adminA = new User(orgA, "Admin A", "admin@orga.io", "hash", AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(adminA, "id", adminAId);
        adminA.assignSingleRole(new Role(RoleName.ADMIN));

        Organization orgB = new Organization("Org B");
        ReflectionTestUtils.setField(orgB, "id", orgBId);
        userB = new User(orgB, "User B", "user@orgb.io", "hash", AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(userB, "id", UUID.randomUUID());
        userB.assignSingleRole(new Role(RoleName.ENGINEER));

        UserPrincipal principal = UserPrincipal.from(adminA);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities())
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void preventsCrossOrganizationUserAccess() {
        when(userRepository.findWithDetailsById(userB.getId())).thenReturn(Optional.of(userB));

        assertThatThrownBy(() -> userService.getOrganizationUser(userB.getId()))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("Cross-organization access denied");
    }

    @Test
    void preventsCrossOrganizationRoleUpdate() {
        when(userRepository.findWithDetailsById(userB.getId())).thenReturn(Optional.of(userB));

        assertThatThrownBy(() -> userService.updateUserRole(userB.getId(), new UpdateUserRoleRequest(RoleName.VIEWER)))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void preventsAdminFromRemovingFinalAdministratorRole() {
        when(userRepository.findWithDetailsById(adminAId)).thenReturn(Optional.of(adminA));
        when(userRepository.countByOrganizationIdAndStatusAndRole(orgAId, AccountStatus.ACTIVE, RoleName.ADMIN))
                .thenReturn(1L);

        assertThatThrownBy(() -> userService.updateUserRole(adminAId, new UpdateUserRoleRequest(RoleName.ENGINEER)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("at least one active administrator");
    }

    @Test
    void preventsAdminFromDeactivatingSelf() {
        when(userRepository.findWithDetailsById(adminAId)).thenReturn(Optional.of(adminA));

        assertThatThrownBy(() -> userService.updateUserStatus(adminAId, new UpdateUserStatusRequest(AccountStatus.DISABLED)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("cannot deactivate their own account");
    }

    @Test
    void disablingSameOrgEngineerRevokesRefreshTokens() {
        Organization orgA = adminA.getOrganization();
        User engineerA = new User(orgA, "Eng A", "eng@orga.io", "hash", AccountStatus.ACTIVE);
        UUID engId = UUID.randomUUID();
        ReflectionTestUtils.setField(engineerA, "id", engId);
        engineerA.assignSingleRole(new Role(RoleName.ENGINEER));

        when(userRepository.findWithDetailsById(engId)).thenReturn(Optional.of(engineerA));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UserResponse updated = userService.updateUserStatus(engId, new UpdateUserStatusRequest(AccountStatus.DISABLED));

        assertThat(updated.accountStatus()).isEqualTo(AccountStatus.DISABLED);
        verify(refreshTokenService).revokeAllForUser(engId);
    }
}
