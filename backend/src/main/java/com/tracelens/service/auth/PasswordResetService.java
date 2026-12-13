package com.tracelens.service.auth;

import com.tracelens.commons.config.AppProperties;
import com.tracelens.commons.exception.BadRequestException;
import com.tracelens.commons.util.TokenHashUtils;
import com.tracelens.entity.auth.PasswordResetToken;
import com.tracelens.entity.user.AccountStatus;
import com.tracelens.entity.user.User;
import com.tracelens.repository.auth.PasswordResetTokenRepository;
import com.tracelens.repository.user.UserRepository;
import com.tracelens.request.auth.ForgotPasswordRequest;
import com.tracelens.request.auth.ResetPasswordRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

/**
 * Handles secure password reset token issuance, single-use validation, and session invalidation.
 */
@Service
public class PasswordResetService {

    private static final int RESET_TOKEN_BYTES = 32;

    private final UserRepository userRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final PasswordResetNotifier passwordResetNotifier;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokenService;
    private final long expirationMinutes;

    public PasswordResetService(
            UserRepository userRepository,
            PasswordResetTokenRepository passwordResetTokenRepository,
            PasswordResetNotifier passwordResetNotifier,
            PasswordEncoder passwordEncoder,
            RefreshTokenService refreshTokenService,
            AppProperties appProperties
    ) {
        this.userRepository = userRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.passwordResetNotifier = passwordResetNotifier;
        this.passwordEncoder = passwordEncoder;
        this.refreshTokenService = refreshTokenService;
        this.expirationMinutes = appProperties.security().passwordReset().expirationMinutes();
    }

    @Transactional
    public void requestReset(ForgotPasswordRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        userRepository.findByEmailIgnoreCase(normalizedEmail).ifPresent(user -> {
            if (user.getAccountStatus() != AccountStatus.ACTIVE) {
                return;
            }
            Instant now = Instant.now();
            passwordResetTokenRepository.invalidateAllActiveByUserId(user.getId(), now);

            String rawToken = TokenHashUtils.generateOpaqueToken(RESET_TOKEN_BYTES);
            String tokenHash = TokenHashUtils.sha256Hex(rawToken);
            Instant expiresAt = now.plus(expirationMinutes, ChronoUnit.MINUTES);

            passwordResetTokenRepository.save(new PasswordResetToken(user, tokenHash, expiresAt));
            passwordResetNotifier.notifyPasswordReset(user, rawToken, expiresAt);
        });
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        String tokenHash = TokenHashUtils.sha256Hex(request.token().trim());
        PasswordResetToken resetToken = passwordResetTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new BadRequestException("Invalid or expired password reset token"));

        Instant now = Instant.now();
        if (resetToken.isUsed() || resetToken.isExpired(now)) {
            throw new BadRequestException("Invalid or expired password reset token");
        }

        User user = resetToken.getUser();
        if (user.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new BadRequestException("Invalid or expired password reset token");
        }

        resetToken.markUsed(now);
        passwordResetTokenRepository.save(resetToken);

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);

        refreshTokenService.revokeAllForUser(user.getId());
    }
}
