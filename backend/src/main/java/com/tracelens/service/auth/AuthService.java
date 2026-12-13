package com.tracelens.service.auth;

import com.tracelens.commons.exception.ConflictException;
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
import com.tracelens.response.auth.AuthResponse;
import com.tracelens.response.auth.OrganizationSummaryResponse;
import com.tracelens.response.user.UserResponse;
import com.tracelens.security.jwt.JwtTokenProvider;
import com.tracelens.security.principal.UserPrincipal;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/**
 * Coordinates user registration, credential authentication, token issuance, and logout.
 */
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider jwtTokenProvider;
    private final RefreshTokenService refreshTokenService;
    private final LoginRateLimiterService loginRateLimiterService;

    public AuthService(
            UserRepository userRepository,
            OrganizationRepository organizationRepository,
            RoleRepository roleRepository,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            JwtTokenProvider jwtTokenProvider,
            RefreshTokenService refreshTokenService,
            LoginRateLimiterService loginRateLimiterService
    ) {
        this.userRepository = userRepository;
        this.organizationRepository = organizationRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtTokenProvider = jwtTokenProvider;
        this.refreshTokenService = refreshTokenService;
        this.loginRateLimiterService = loginRateLimiterService;
    }

    @Transactional
    public AuthResult register(RegisterRequest request, boolean includeRefreshTokenInBody) {
        String normalizedEmail = normalizeEmail(request.email());
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ConflictException("An account with this email already exists");
        }

        Organization organization = organizationRepository.save(
                new Organization(request.organizationName().trim())
        );
        Role adminRole = roleRepository.findByName(RoleName.ADMIN)
                .orElseThrow(() -> new IllegalStateException("ADMIN role is not seeded"));

        User user = new User(
                organization,
                request.fullName().trim(),
                normalizedEmail,
                passwordEncoder.encode(request.password()),
                AccountStatus.ACTIVE
        );
        user.assignSingleRole(adminRole);
        User savedUser = userRepository.save(user);

        UserPrincipal principal = UserPrincipal.from(savedUser);
        String accessToken = jwtTokenProvider.generateAccessToken(principal);
        RefreshTokenService.IssuedRefreshToken refreshToken = refreshTokenService.issueNewSession(savedUser);

        return buildResult(savedUser, accessToken, refreshToken.rawToken(), includeRefreshTokenInBody);
    }

    @Transactional
    public AuthResult login(LoginRequest request, String clientIp, boolean includeRefreshTokenInBody) {
        String normalizedEmail = normalizeEmail(request.email());
        String rateKey = (clientIp == null ? "unknown" : clientIp) + "|" + normalizedEmail;
        loginRateLimiterService.checkAllowed(rateKey);

        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(normalizedEmail, request.password())
            );
        } catch (DisabledException ex) {
            throw ex;
        } catch (AuthenticationException ex) {
            loginRateLimiterService.recordFailure(rateKey);
            throw ex;
        }

        loginRateLimiterService.reset(rateKey);
        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        User user = userRepository.findWithDetailsById(principal.getUserId())
                .orElseThrow(() -> new IllegalStateException("Authenticated user missing from database"));

        String accessToken = jwtTokenProvider.generateAccessToken(principal);
        RefreshTokenService.IssuedRefreshToken refreshToken = refreshTokenService.issueNewSession(user);

        return buildResult(user, accessToken, refreshToken.rawToken(), includeRefreshTokenInBody);
    }

    @Transactional(noRollbackFor = com.tracelens.commons.exception.UnauthorizedException.class)
    public AuthResult refresh(String rawRefreshToken, boolean includeRefreshTokenInBody) {
        RefreshTokenService.RotatedSession rotated = refreshTokenService.rotateToken(rawRefreshToken);
        UserPrincipal principal = UserPrincipal.from(rotated.user());
        String accessToken = jwtTokenProvider.generateAccessToken(principal);
        return buildResult(rotated.user(), accessToken, rotated.rawRefreshToken(), includeRefreshTokenInBody);
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        refreshTokenService.revokeSession(rawRefreshToken);
    }

    private AuthResult buildResult(
            User user,
            String accessToken,
            String rawRefreshToken,
            boolean includeRefreshTokenInBody
    ) {
        AuthResponse response = new AuthResponse(
                accessToken,
                includeRefreshTokenInBody ? rawRefreshToken : null,
                "Bearer",
                jwtTokenProvider.getAccessExpirationSeconds(),
                UserResponse.from(user),
                new OrganizationSummaryResponse(
                        user.getOrganization().getId(),
                        user.getOrganization().getName()
                )
        );
        return new AuthResult(response, rawRefreshToken, refreshTokenService.getRefreshExpirationSeconds());
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    public record AuthResult(AuthResponse response, String rawRefreshToken, long refreshMaxAgeSeconds) {
    }
}
