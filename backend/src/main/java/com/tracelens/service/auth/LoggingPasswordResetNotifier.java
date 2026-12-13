package com.tracelens.service.auth;

import com.tracelens.entity.user.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Default non-secret password reset notifier; never logs raw reset tokens or credentials.
 */
@Component
public class LoggingPasswordResetNotifier implements PasswordResetNotifier {

    private static final Logger log = LoggerFactory.getLogger(LoggingPasswordResetNotifier.class);

    @Override
    public void notifyPasswordReset(User user, String rawResetToken, Instant expiresAt) {
        log.info("Password reset token generated for userId={} expiringAt={} (email delivery integration pending)",
                user.getId(), expiresAt);
    }
}
