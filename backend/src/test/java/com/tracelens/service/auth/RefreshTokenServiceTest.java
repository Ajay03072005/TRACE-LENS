package com.tracelens.service.auth;

import com.tracelens.commons.config.AppProperties;
import com.tracelens.commons.exception.ForbiddenException;
import com.tracelens.commons.exception.UnauthorizedException;
import com.tracelens.commons.util.TokenHashUtils;
import com.tracelens.entity.auth.Organization;
import com.tracelens.entity.auth.RefreshToken;
import com.tracelens.entity.auth.Role;
import com.tracelens.entity.auth.RoleName;
import com.tracelens.entity.user.AccountStatus;
import com.tracelens.entity.user.User;
import com.tracelens.repository.auth.RefreshTokenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    private RefreshTokenService refreshTokenService;
    private User activeUser;

    @BeforeEach
    void setUp() {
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
        refreshTokenService = new RefreshTokenService(refreshTokenRepository, props);

        Organization org = new Organization("Acme");
        activeUser = new User(org, "Jane", "jane@acme.io", "hash", AccountStatus.ACTIVE);
        activeUser.assignSingleRole(new Role(RoleName.ADMIN));
    }

    @Test
    void rotatesValidRefreshTokenWithinSameFamily() {
        String rawToken = "valid-raw-refresh-token";
        UUID familyId = UUID.randomUUID();
        RefreshToken stored = new RefreshToken(
                activeUser,
                TokenHashUtils.sha256Hex(rawToken),
                familyId,
                Instant.now().plusSeconds(3600)
        );
        when(refreshTokenRepository.findByTokenHash(TokenHashUtils.sha256Hex(rawToken)))
                .thenReturn(Optional.of(stored));
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));

        RefreshTokenService.RotatedSession rotated = refreshTokenService.rotateToken(rawToken);

        assertThat(stored.isRevoked()).isTrue();
        assertThat(rotated.rawRefreshToken()).isNotBlank().isNotEqualTo(rawToken);

        ArgumentCaptor<RefreshToken> savedCaptor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository, org.mockito.Mockito.times(2)).save(savedCaptor.capture());
        RefreshToken issuedNext = savedCaptor.getAllValues().get(1);
        assertThat(issuedNext.getTokenFamilyId()).isEqualTo(familyId);
        assertThat(issuedNext.getTokenHash()).isEqualTo(TokenHashUtils.sha256Hex(rotated.rawRefreshToken()));
    }

    @Test
    void detectsRevokedTokenReuseAndRevokesEntireFamily() {
        String reusedRawToken = "reused-raw-token";
        UUID familyId = UUID.randomUUID();
        RefreshToken revoked = new RefreshToken(
                activeUser,
                TokenHashUtils.sha256Hex(reusedRawToken),
                familyId,
                Instant.now().plusSeconds(3600)
        );
        revoked.revoke(Instant.now().minusSeconds(30));

        when(refreshTokenRepository.findByTokenHash(TokenHashUtils.sha256Hex(reusedRawToken)))
                .thenReturn(Optional.of(revoked));

        assertThatThrownBy(() -> refreshTokenService.rotateToken(reusedRawToken))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("reuse detected");

        verify(refreshTokenRepository).revokeActiveByFamilyId(eq(familyId), any(Instant.class));
    }

    @Test
    void rejectsExpiredRefreshToken() {
        String expiredRaw = "expired-raw";
        RefreshToken expired = new RefreshToken(
                activeUser,
                TokenHashUtils.sha256Hex(expiredRaw),
                UUID.randomUUID(),
                Instant.now().minusSeconds(10)
        );
        when(refreshTokenRepository.findByTokenHash(TokenHashUtils.sha256Hex(expiredRaw)))
                .thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> refreshTokenService.rotateToken(expiredRaw))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("expired");
    }

    @Test
    void revokesFamilyAndRejectsDisabledUserOnRefresh() {
        Organization org = new Organization("Acme");
        User disabled = new User(org, "Disabled", "disabled@acme.io", "hash", AccountStatus.DISABLED);
        disabled.assignSingleRole(new Role(RoleName.VIEWER));

        String rawToken = "disabled-user-token";
        UUID familyId = UUID.randomUUID();
        RefreshToken stored = new RefreshToken(
                disabled,
                TokenHashUtils.sha256Hex(rawToken),
                familyId,
                Instant.now().plusSeconds(3600)
        );
        when(refreshTokenRepository.findByTokenHash(TokenHashUtils.sha256Hex(rawToken)))
                .thenReturn(Optional.of(stored));

        assertThatThrownBy(() -> refreshTokenService.rotateToken(rawToken))
                .isInstanceOf(ForbiddenException.class);

        verify(refreshTokenRepository).revokeActiveByFamilyId(eq(familyId), any(Instant.class));
    }
}
