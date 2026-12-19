package com.tracelens.service.application;

import com.tracelens.commons.constants.ApiConstants;
import com.tracelens.commons.exception.BadRequestException;
import com.tracelens.commons.exception.ResourceNotFoundException;
import com.tracelens.commons.util.TokenHashUtils;
import com.tracelens.entity.application.ApiKeyStatus;
import com.tracelens.entity.application.Application;
import com.tracelens.entity.application.ApplicationApiKey;
import com.tracelens.entity.application.ApplicationStatus;
import com.tracelens.repository.application.ApplicationApiKeyRepository;
import com.tracelens.request.application.CreateApiKeyRequest;
import com.tracelens.request.application.RotateApiKeyRequest;
import com.tracelens.response.application.ApplicationApiKeyCreatedResponse;
import com.tracelens.response.application.ApplicationApiKeyResponse;
import com.tracelens.security.principal.OrganizationAccessValidator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Generates, masks, rotates, and revokes organization-scoped application API keys.
 * Plaintext keys are returned strictly once on creation or rotation and never stored or logged.
 */
@Service
public class ApplicationApiKeyService {

    private static final int KEY_RANDOM_BYTES = 32;
    private static final int VISIBLE_PREFIX_CHARS = 14;

    private final ApplicationApiKeyRepository apiKeyRepository;
    private final ApplicationService applicationService;
    private final OrganizationAccessValidator organizationAccessValidator;

    public ApplicationApiKeyService(
            ApplicationApiKeyRepository apiKeyRepository,
            ApplicationService applicationService,
            OrganizationAccessValidator organizationAccessValidator
    ) {
        this.apiKeyRepository = apiKeyRepository;
        this.applicationService = applicationService;
        this.organizationAccessValidator = organizationAccessValidator;
    }

    @Transactional
    public ApplicationApiKeyCreatedResponse generateApiKey(UUID applicationId, CreateApiKeyRequest request) {
        UUID organizationId = organizationAccessValidator.currentOrganizationId();
        Application application = applicationService.loadOwnedApplication(applicationId, organizationId);
        if (application.getStatus() != ApplicationStatus.ACTIVE) {
            throw new BadRequestException("API keys can only be generated for ACTIVE applications");
        }

        return issueAndPersistKey(application, request.keyName().trim(), request.expiresAt());
    }

    @Transactional(readOnly = true)
    public List<ApplicationApiKeyResponse> listApiKeys(UUID applicationId) {
        UUID organizationId = organizationAccessValidator.currentOrganizationId();
        applicationService.loadOwnedApplication(applicationId, organizationId);

        Instant now = Instant.now();
        return apiKeyRepository.findAllByApplicationIdAndOrganizationIdOrderByCreatedAtDesc(applicationId, organizationId)
                .stream()
                .map(key -> ApplicationApiKeyResponse.from(key, now))
                .toList();
    }

    @Transactional(readOnly = true)
    public ApplicationApiKeyResponse getApiKey(UUID applicationId, UUID keyId) {
        UUID organizationId = organizationAccessValidator.currentOrganizationId();
        applicationService.loadOwnedApplication(applicationId, organizationId);

        ApplicationApiKey key = loadOwnedKey(keyId, applicationId, organizationId);
        return ApplicationApiKeyResponse.from(key, Instant.now());
    }

    @Transactional
    public ApplicationApiKeyCreatedResponse rotateApiKey(
            UUID applicationId,
            UUID keyId,
            RotateApiKeyRequest request
    ) {
        UUID organizationId = organizationAccessValidator.currentOrganizationId();
        Application application = applicationService.loadOwnedApplication(applicationId, organizationId);
        if (application.getStatus() != ApplicationStatus.ACTIVE) {
            throw new BadRequestException("API keys can only be rotated for ACTIVE applications");
        }

        ApplicationApiKey existing = loadOwnedKey(keyId, applicationId, organizationId);
        Instant now = Instant.now();
        if (existing.resolveEffectiveStatus(now) == ApiKeyStatus.REVOKED) {
            throw new BadRequestException("Cannot rotate an already revoked API key");
        }

        // Immediate revocation policy during rotation so only the newly issued key remains valid.
        existing.revoke(now);
        apiKeyRepository.save(existing);

        String nextName = request != null && request.keyName() != null && !request.keyName().isBlank()
                ? request.keyName().trim()
                : existing.getKeyName();
        Instant nextExpiry = request != null && request.expiresAt() != null
                ? request.expiresAt()
                : existing.getExpiresAt();

        if (nextExpiry != null && !nextExpiry.isAfter(now)) {
            nextExpiry = null;
        }

        return issueAndPersistKey(application, nextName, nextExpiry);
    }

    @Transactional
    public void revokeApiKey(UUID applicationId, UUID keyId) {
        UUID organizationId = organizationAccessValidator.currentOrganizationId();
        applicationService.loadOwnedApplication(applicationId, organizationId);

        ApplicationApiKey key = loadOwnedKey(keyId, applicationId, organizationId);
        if (key.getRevokedAt() == null) {
            key.revoke(Instant.now());
            apiKeyRepository.save(key);
        }
    }

    private ApplicationApiKeyCreatedResponse issueAndPersistKey(
            Application application,
            String keyName,
            Instant expiresAt
    ) {
        String rawSecret = TokenHashUtils.generateOpaqueToken(KEY_RANDOM_BYTES);
        String plaintextApiKey = ApiConstants.API_KEY_PREFIX_BASE + rawSecret;
        String keyPrefix = plaintextApiKey.substring(0, Math.min(VISIBLE_PREFIX_CHARS, plaintextApiKey.length()));
        String keyHash = TokenHashUtils.sha256Hex(plaintextApiKey);

        ApplicationApiKey saved = apiKeyRepository.save(new ApplicationApiKey(
                application,
                application.getOrganization(),
                keyName,
                keyPrefix,
                keyHash,
                expiresAt
        ));
        return ApplicationApiKeyCreatedResponse.from(saved, plaintextApiKey);
    }

    private ApplicationApiKey loadOwnedKey(UUID keyId, UUID applicationId, UUID organizationId) {
        return apiKeyRepository.findByIdAndApplicationIdAndOrganizationId(keyId, applicationId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("API key", keyId));
    }
}
