package com.tracelens.service.auth;

import com.tracelens.commons.config.AppProperties;
import com.tracelens.commons.exception.BadRequestException;
import com.tracelens.commons.util.TokenHashUtils;
import com.tracelens.entity.auth.Organization;
import com.tracelens.entity.auth.PasswordResetToken;
import com.tracelens.entity.auth.Role;
import com.tracelens.entity.auth.RoleName;
import com.tracelens.entity.user.AccountStatus;
import com.tracelens.entity.user.User;
import com.tracelens.repository.auth.PasswordResetTokenRepository;
import com.tracelens.repository.user.UserRepository;
import com.tracelens.request.auth.ForgotPasswordRequest;
import com.tracelens.request.auth.ResetPasswordRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PasswordResetServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordResetTokenRepository passwordResetTokenRepository;
    @Mock
    private PasswordResetNotifier passwordResetNotifier;
    @Mock
    private RefreshTokenService refreshTokenService;

    private PasswordEncoder passwordEncoder;
    private PasswordResetService passwordResetService;
    private User activeUser;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder(4);
        AppProperties props = new AppProperties(
                new AppProperties.Cors(List.of("http://localhost:5173"), List.of("GET"), List.of("*"), true, 3600),
                new AppProperties.Pagination(20, 100),
                new AppProperties.Security(
                        new AppProperties.Security.Jwt("unit-test-secret-key-at-least-32-bytes-long!", "tracelens", 900_000L, 604_800_000L),
                        new AppProperties.Security.Cookie("tracelens_refresh_token", false, "Lax"),
                        new AppProperties.Security.RateLimit(5, 60),
                        new AppProperties.Security.PasswordReset(15),
                        null
                ),
                null
        );
        passwordResetService = new PasswordResetService(
                userRepository,
                passwordResetTokenRepository,
                passwordResetNotifier,
                passwordEncoder,
                refreshTokenService,
                props
        );

        activeUser = new User(new Organization("Acme"), "Jane", "jane@acme.io",
                passwordEncoder.encode("OldPass123!"), AccountStatus.ACTIVE);
        activeUser.assignSingleRole(new Role(RoleName.ADMIN));
    }

    @Test
    void generatesHashedResetTokenWithoutThrowingForUnknownEmail() {
        when(userRepository.findByEmailIgnoreCase("unknown@acme.io")).thenReturn(Optional.empty());

        passwordResetService.requestReset(new ForgotPasswordRequest("unknown@acme.io"));

        verify(passwordResetTokenRepository, never()).save(any());
        verify(passwordResetNotifier, never()).notifyPasswordReset(any(), any(), any());
    }

    @Test
    void validResetUpdatesPasswordMarksTokenUsedAndRevokesSessions() {
        String rawToken = "valid-reset-token";
        PasswordResetToken stored = new PasswordResetToken(
                activeUser,
                TokenHashUtils.sha256Hex(rawToken),
                Instant.now().plusSeconds(600)
        );
        when(passwordResetTokenRepository.findByTokenHash(TokenHashUtils.sha256Hex(rawToken)))
                .thenReturn(Optional.of(stored));

        passwordResetService.resetPassword(new ResetPasswordRequest(rawToken, "NewStrongPass99!"));

        assertThat(stored.isUsed()).isTrue();
        assertThat(passwordEncoder.matches("NewStrongPass99!", activeUser.getPasswordHash())).isTrue();
        verify(refreshTokenService).revokeAllForUser(activeUser.getId());
    }

    @Test
    void rejectsExpiredResetToken() {
        String rawToken = "expired-reset-token";
        PasswordResetToken stored = new PasswordResetToken(
                activeUser,
                TokenHashUtils.sha256Hex(rawToken),
                Instant.now().minusSeconds(60)
        );
        when(passwordResetTokenRepository.findByTokenHash(TokenHashUtils.sha256Hex(rawToken)))
                .thenReturn(Optional.of(stored));

        assertThatThrownBy(() -> passwordResetService.resetPassword(
                new ResetPasswordRequest(rawToken, "NewStrongPass99!")))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void rejectsReusedResetToken() {
        String rawToken = "reused-reset-token";
        PasswordResetToken stored = new PasswordResetToken(
                activeUser,
                TokenHashUtils.sha256Hex(rawToken),
                Instant.now().plusSeconds(600)
        );
        stored.markUsed(Instant.now().minusSeconds(10));
        when(passwordResetTokenRepository.findByTokenHash(TokenHashUtils.sha256Hex(rawToken)))
                .thenReturn(Optional.of(stored));

        assertThatThrownBy(() -> passwordResetService.resetPassword(
                new ResetPasswordRequest(rawToken, "NewStrongPass99!")))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void storesOnlyTokenHashWhenIssuingResetToken() {
        when(userRepository.findByEmailIgnoreCase("jane@acme.io")).thenReturn(Optional.of(activeUser));

        passwordResetService.requestReset(new ForgotPasswordRequest("jane@acme.io"));

        ArgumentCaptor<String> rawCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<PasswordResetToken> entityCaptor = ArgumentCaptor.forClass(PasswordResetToken.class);
        verify(passwordResetNotifier).notifyPasswordReset(eqOrAny(activeUser), rawCaptor.capture(), any());
        verify(passwordResetTokenRepository).save(entityCaptor.capture());

        String rawToken = rawCaptor.getValue();
        assertThat(entityCaptor.getValue().getTokenHash()).isEqualTo(TokenHashUtils.sha256Hex(rawToken));
        assertThat(entityCaptor.getValue().getTokenHash()).isNotEqualTo(rawToken);
    }

    private User eqOrAny(User user) {
        return org.mockito.ArgumentMatchers.eq(user);
    }
}
