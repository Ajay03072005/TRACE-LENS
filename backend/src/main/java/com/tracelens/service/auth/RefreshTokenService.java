package com.tracelens.service.auth;

import com.tracelens.commons.config.AppProperties;
import com.tracelens.commons.exception.ErrorCode;
import com.tracelens.commons.exception.ForbiddenException;
import com.tracelens.commons.exception.UnauthorizedException;
import com.tracelens.commons.util.TokenHashUtils;
import com.tracelens.entity.auth.RefreshToken;
import com.tracelens.entity.user.AccountStatus;
import com.tracelens.entity.user.User;
import com.tracelens.repository.auth.RefreshTokenRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Manages hashed refresh tokens, rotation, and reuse detection across token families.
 */
@Service
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);
    private static final int TOKEN_BYTE_LENGTH = 48;

    private final RefreshTokenRepository refreshTokenRepository;
    private final long refreshExpirationMs;

    public RefreshTokenService(
            RefreshTokenRepository refreshTokenRepository,
            AppProperties appProperties
    ) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.refreshExpirationMs = appProperties.security().jwt().refreshExpirationMs();
    }

    @Transactional
    public IssuedRefreshToken issueNewSession(User user) {
        UUID familyId = UUID.randomUUID();
        return persistNewToken(user, familyId, Instant.now());
    }

    @Transactional(noRollbackFor = UnauthorizedException.class)
    public RotatedSession rotateToken(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new UnauthorizedException(ErrorCode.INVALID_TOKEN, "Refresh token is required");
        }
        String hash = TokenHashUtils.sha256Hex(rawRefreshToken.trim());
        RefreshToken existing = refreshTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> new UnauthorizedException(ErrorCode.INVALID_TOKEN, "Invalid refresh token"));

        Instant now = Instant.now();
        if (existing.isRevoked()) {
            log.warn("Refresh token reuse detected for userId={} familyId={}; revoking token family",
                    existing.getUser().getId(), existing.getTokenFamilyId());
            refreshTokenRepository.revokeActiveByFamilyId(existing.getTokenFamilyId(), now);
            throw new UnauthorizedException(ErrorCode.INVALID_TOKEN, "Refresh token reuse detected. Session invalidated.");
        }

        if (existing.isExpired(now)) {
            existing.revoke(now);
            refreshTokenRepository.save(existing);
            throw new UnauthorizedException(ErrorCode.INVALID_TOKEN, "Refresh token expired");
        }

        User user = existing.getUser();
        if (user.getAccountStatus() != AccountStatus.ACTIVE) {
            refreshTokenRepository.revokeActiveByFamilyId(existing.getTokenFamilyId(), now);
            throw new ForbiddenException(ErrorCode.ACCOUNT_DISABLED, "Account is disabled. Contact your administrator.");
        }

        existing.revoke(now);
        refreshTokenRepository.save(existing);

        IssuedRefreshToken nextToken = persistNewToken(user, existing.getTokenFamilyId(), now);
        return new RotatedSession(user, nextToken.rawToken(), nextToken.expiresAt());
    }

    @Transactional
    public void revokeSession(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        String hash = TokenHashUtils.sha256Hex(rawRefreshToken.trim());
        refreshTokenRepository.findByTokenHash(hash).ifPresent(token ->
                refreshTokenRepository.revokeActiveByFamilyId(token.getTokenFamilyId(), Instant.now()));
    }

    @Transactional
    public void revokeAllForUser(UUID userId) {
        refreshTokenRepository.revokeAllActiveByUserId(userId, Instant.now());
    }

    public long getRefreshExpirationSeconds() {
        return Math.max(1L, refreshExpirationMs / 1000L);
    }

    private IssuedRefreshToken persistNewToken(User user, UUID familyId, Instant now) {
        String rawToken = TokenHashUtils.generateOpaqueToken(TOKEN_BYTE_LENGTH);
        String tokenHash = TokenHashUtils.sha256Hex(rawToken);
        Instant expiresAt = now.plusMillis(refreshExpirationMs);
        refreshTokenRepository.save(new RefreshToken(user, tokenHash, familyId, expiresAt));
        return new IssuedRefreshToken(rawToken, expiresAt);
    }

    public record IssuedRefreshToken(String rawToken, Instant expiresAt) {
    }

    public record RotatedSession(User user, String rawRefreshToken, Instant expiresAt) {
    }
}
