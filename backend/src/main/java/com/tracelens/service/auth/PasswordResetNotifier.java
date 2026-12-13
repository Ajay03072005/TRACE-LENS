package com.tracelens.service.auth;

import com.tracelens.entity.user.User;

import java.time.Instant;

/**
 * Abstraction for delivering password reset instructions without coupling auth logic to a specific email provider.
 */
public interface PasswordResetNotifier {

    void notifyPasswordReset(User user, String rawResetToken, Instant expiresAt);
}
