package com.tracelens.service.application;

import com.tracelens.commons.constants.ApiConstants;
import com.tracelens.commons.exception.ErrorCode;
import com.tracelens.commons.exception.ForbiddenException;
import com.tracelens.commons.exception.UnauthorizedException;
import com.tracelens.commons.util.TokenHashUtils;
import com.tracelens.entity.application.ApiKeyStatus;
import com.tracelens.entity.application.Application;
import com.tracelens.entity.application.ApplicationApiKey;
import com.tracelens.entity.application.ApplicationStatus;
import com.tracelens.repository.application.ApplicationApiKeyRepository;
import com.tracelens.security.apikey.ApplicationApiKeyContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Reusable Phase 3 preparation service that authenticates external application ingestion API keys
 * without interacting with user JWT authentication.
 */
@Service
public class ApiKeyAuthenticationService {

    private final ApplicationApiKeyRepository apiKeyRepository;

    public ApiKeyAuthenticationService(ApplicationApiKeyRepository apiKeyRepository) {
        this.apiKeyRepository = apiKeyRepository;
    }

    @Transactional(noRollbackFor = {UnauthorizedException.class, ForbiddenException.class})
    public ApplicationApiKeyContext authenticate(String rawApiKey) {
        if (rawApiKey == null || rawApiKey.isBlank()
                || !rawApiKey.trim().startsWith(ApiConstants.API_KEY_PREFIX_BASE)) {
            throw new UnauthorizedException(ErrorCode.INVALID_TOKEN, "Invalid application API key");
        }

        String hash = TokenHashUtils.sha256Hex(rawApiKey.trim());
        ApplicationApiKey apiKey = apiKeyRepository.findByKeyHash(hash)
                .orElseThrow(() -> new UnauthorizedException(ErrorCode.INVALID_TOKEN, "Invalid application API key"));

        Instant now = Instant.now();
        ApiKeyStatus effectiveStatus = apiKey.resolveEffectiveStatus(now);
        if (effectiveStatus == ApiKeyStatus.REVOKED) {
            throw new UnauthorizedException(ErrorCode.INVALID_TOKEN, "Application API key has been revoked");
        }
        if (effectiveStatus == ApiKeyStatus.EXPIRED) {
            throw new UnauthorizedException(ErrorCode.INVALID_TOKEN, "Application API key has expired");
        }

        Application application = apiKey.getApplication();
        if (application.getStatus() != ApplicationStatus.ACTIVE) {
            throw new ForbiddenException("Target application is not active");
        }

        apiKey.markUsed(now);
        apiKeyRepository.save(apiKey);

        return new ApplicationApiKeyContext(
                apiKey.getId(),
                application.getId(),
                apiKey.getOrganization().getId(),
                application.getName(),
                application.getEnvironment(),
                apiKey.getKeyPrefix()
        );
    }
}
