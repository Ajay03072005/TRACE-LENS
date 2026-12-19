package com.tracelens.service.auth;

import com.tracelens.commons.config.AppProperties;
import com.tracelens.commons.exception.ConflictException;
import com.tracelens.commons.exception.RateLimitExceededException;
import com.tracelens.entity.auth.Organization;
import com.tracelens.entity.auth.Role;
import com.tracelens.entity.auth.RoleName;
import com.tracelens.entity.user.AccountStatus;
import com.tracelens.entity.user.User;
import com.tracelens.repository.auth.OrganizationRepository;
import com.tracelens.repository.auth.RoleRepository;
import com.tracelens.repository.user.UserRepository;
import com.tracelens.request.auth.LoginRequest;
import com.tracelens.request.auth.RegisterRequest;
import com.tracelens.security.jwt.JwtTokenProvider;
import com.tracelens.security.principal.UserPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private OrganizationRepository organizationRepository;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private AuthenticationManager authenticationManager;
    @Mock
    private RefreshTokenService refreshTokenService;

    private PasswordEncoder passwordEncoder;
    private JwtTokenProvider jwtTokenProvider;
    private LoginRateLimiterService rateLimiterService;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder(4);
        AppProperties props = new AppProperties(
                new AppProperties.Cors(List.of("http://localhost:5173"), List.of("GET"), List.of("*"), true, 3600),
                new AppProperties.Pagination(20, 100),
                new AppProperties.Security(
                        new AppProperties.Security.Jwt("unit-test-secret-key-at-least-32-bytes-long!", "tracelens", 900_000L, 604_800_000L),
                        new AppProperties.Security.Cookie("tracelens_refresh_token", false, "Lax"),
                        new AppProperties.Security.RateLimit(3, 60),
                        new AppProperties.Security.PasswordReset(15),
                        null
                ),
                null
        );
        jwtTokenProvider = new JwtTokenProvider(props);
        rateLimiterService = new LoginRateLimiterService(props);
        authService = new AuthService(
                userRepository,
                organizationRepository,
                roleRepository,
                passwordEncoder,
                authenticationManager,
                jwtTokenProvider,
                refreshTokenService,
                rateLimiterService
        );
    }

    @Test
    void registersNewUserWithOrganizationAdminRoleAndHashedPassword() {
        when(userRepository.existsByEmailIgnoreCase("jane@acme.io")).thenReturn(false);
        when(organizationRepository.save(any(Organization.class))).thenAnswer(inv -> {
            Organization org = inv.getArgument(0);
            ReflectionTestUtils.setField(org, "id", UUID.randomUUID());
            return org;
        });
        when(roleRepository.findByName(RoleName.ADMIN)).thenReturn(Optional.of(new Role(RoleName.ADMIN)));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            ReflectionTestUtils.setField(u, "id", UUID.randomUUID());
            return u;
        });
        when(refreshTokenService.issueNewSession(any(User.class)))
                .thenReturn(new RefreshTokenService.IssuedRefreshToken("raw-refresh-123", Instant.now().plusSeconds(3600)));

        AuthService.AuthResult result = authService.register(
                new RegisterRequest("Jane Doe", "Jane@Acme.io", "StrongPass1!", "Acme Inc"),
                true
        );

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        org.mockito.Mockito.verify(userRepository).save(userCaptor.capture());
        User saved = userCaptor.getValue();

        assertThat(saved.getEmail()).isEqualTo("jane@acme.io");
        assertThat(saved.getAccountStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(saved.getPrimaryRole()).isEqualTo(RoleName.ADMIN);
        assertThat(passwordEncoder.matches("StrongPass1!", saved.getPasswordHash())).isTrue();
        assertThat(result.response().accessToken()).isNotBlank();
        assertThat(result.response().refreshToken()).isEqualTo("raw-refresh-123");
        assertThat(result.response().organization().name()).isEqualTo("Acme Inc");
    }

    @Test
    void rejectsDuplicateEmailRegistration() {
        when(userRepository.existsByEmailIgnoreCase("jane@acme.io")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(
                new RegisterRequest("Jane Doe", "jane@acme.io", "StrongPass1!", "Acme Inc"),
                true
        )).isInstanceOf(ConflictException.class);
    }

    @Test
    void authenticatesValidCredentialsAndReturnsTokens() {
        Organization org = new Organization("Acme");
        ReflectionTestUtils.setField(org, "id", UUID.randomUUID());
        User user = new User(org, "Jane", "jane@acme.io", "hash", AccountStatus.ACTIVE);
        UUID userId = UUID.randomUUID();
        ReflectionTestUtils.setField(user, "id", userId);
        user.assignSingleRole(new Role(RoleName.ADMIN));
        UserPrincipal principal = UserPrincipal.from(user);

        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenReturn(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
        when(userRepository.findWithDetailsById(userId)).thenReturn(Optional.of(user));
        when(refreshTokenService.issueNewSession(user))
                .thenReturn(new RefreshTokenService.IssuedRefreshToken("refresh-abc", Instant.now().plusSeconds(3600)));

        AuthService.AuthResult result = authService.login(new LoginRequest("jane@acme.io", "StrongPass1!"), "127.0.0.1", false);

        assertThat(result.response().accessToken()).isNotBlank();
        assertThat(result.response().refreshToken()).isNull();
        assertThat(result.rawRefreshToken()).isEqualTo("refresh-abc");
        assertThat(result.response().user().email()).isEqualTo("jane@acme.io");
    }

    @Test
    void enforcesBruteForceRateLimitAfterRepeatedFailedLogins() {
        when(authenticationManager.authenticate(any()))
                .thenThrow(new BadCredentialsException("Bad credentials"));

        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> authService.login(new LoginRequest("jane@acme.io", "Wrong1!"), "10.0.0.5", true))
                    .isInstanceOf(BadCredentialsException.class);
        }

        assertThatThrownBy(() -> authService.login(new LoginRequest("jane@acme.io", "Wrong1!"), "10.0.0.5", true))
                .isInstanceOf(RateLimitExceededException.class);
    }

    @Test
    void propagatesDisabledExceptionForDisabledAccount() {
        when(authenticationManager.authenticate(any()))
                .thenThrow(new DisabledException("Account is disabled"));

        assertThatThrownBy(() -> authService.login(new LoginRequest("disabled@acme.io", "StrongPass1!"), "127.0.0.1", true))
                .isInstanceOf(DisabledException.class);
    }
}
