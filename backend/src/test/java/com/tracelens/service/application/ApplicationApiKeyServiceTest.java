package com.tracelens.service.application;

import com.tracelens.commons.constants.ApiConstants;
import com.tracelens.commons.exception.BadRequestException;
import com.tracelens.commons.exception.ForbiddenException;
import com.tracelens.commons.exception.ResourceNotFoundException;
import com.tracelens.commons.exception.UnauthorizedException;
import com.tracelens.commons.util.TokenHashUtils;
import com.tracelens.entity.application.ApiKeyStatus;
import com.tracelens.entity.application.Application;
import com.tracelens.entity.application.ApplicationApiKey;
import com.tracelens.entity.application.ApplicationStatus;
import com.tracelens.entity.application.ApplicationType;
import com.tracelens.entity.application.EnvironmentType;
import com.tracelens.entity.auth.Organization;
import com.tracelens.entity.auth.Role;
import com.tracelens.entity.auth.RoleName;
import com.tracelens.entity.user.AccountStatus;
import com.tracelens.entity.user.User;
import com.tracelens.repository.application.ApplicationApiKeyRepository;
import com.tracelens.request.application.CreateApiKeyRequest;
import com.tracelens.request.application.RotateApiKeyRequest;
import com.tracelens.response.application.ApplicationApiKeyCreatedResponse;
import com.tracelens.response.application.ApplicationApiKeyResponse;
import com.tracelens.security.apikey.ApplicationApiKeyContext;
import com.tracelens.security.principal.OrganizationAccessValidator;
import com.tracelens.security.principal.UserPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ApplicationApiKeyServiceTest {

    @Mock
    private ApplicationApiKeyRepository apiKeyRepository;
    @Mock
    private ApplicationService applicationService;

    private ApplicationApiKeyService apiKeyService;
    private ApiKeyAuthenticationService authService;
    private Organization org;
    private UUID orgId;
    private Application app;
    private UUID appId;

    @BeforeEach
    void setUp() {
        apiKeyService = new ApplicationApiKeyService(
                apiKeyRepository,
                applicationService,
                new OrganizationAccessValidator()
        );
        authService = new ApiKeyAuthenticationService(apiKeyRepository);

        orgId = UUID.randomUUID();
        org = new Organization("Org A");
        ReflectionTestUtils.setField(org, "id", orgId);

        appId = UUID.randomUUID();
        app = new Application(
                org, "checkout-api", null, ApplicationType.BACKEND_SERVICE,
                "Spring Boot", null, EnvironmentType.PRODUCTION, ApplicationStatus.ACTIVE);
        ReflectionTestUtils.setField(app, "id", appId);

        User admin = new User(org, "Admin", "admin@orga.io", "hash", AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(admin, "id", UUID.randomUUID());
        admin.assignSingleRole(new Role(RoleName.ADMIN));
        UserPrincipal principal = UserPrincipal.from(admin);

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void generatesHashedKeyAndReturnsPlaintextOnlyOnce() {
        when(applicationService.loadOwnedApplication(appId, orgId)).thenReturn(app);
        when(apiKeyRepository.save(any(ApplicationApiKey.class))).thenAnswer(inv -> {
            ApplicationApiKey k = inv.getArgument(0);
            ReflectionTestUtils.setField(k, "id", UUID.randomUUID());
            return k;
        });

        ApplicationApiKeyCreatedResponse created = apiKeyService.generateApiKey(
                appId, new CreateApiKeyRequest("prod-ingest", null));

        assertThat(created.apiKey()).startsWith(ApiConstants.API_KEY_PREFIX_BASE);
        assertThat(created.maskedKey()).startsWith(created.keyPrefix()).contains("••••");

        ArgumentCaptor<ApplicationApiKey> savedCaptor = ArgumentCaptor.forClass(ApplicationApiKey.class);
        verify(apiKeyRepository).save(savedCaptor.capture());
        ApplicationApiKey persisted = savedCaptor.getValue();

        assertThat(persisted.getKeyHash()).isEqualTo(TokenHashUtils.sha256Hex(created.apiKey()));
        assertThat(persisted.getKeyHash()).isNotEqualTo(created.apiKey());

        when(apiKeyRepository.findAllByApplicationIdAndOrganizationIdOrderByCreatedAtDesc(appId, orgId))
                .thenReturn(List.of(persisted));
        List<ApplicationApiKeyResponse> listed = apiKeyService.listApiKeys(appId);
        assertThat(listed).hasSize(1);
        assertThat(listed.get(0).maskedKey()).doesNotContain(created.apiKey());
    }

    @Test
    void authenticatesValidKeyAndTracksLastUsedTimestamp() {
        String rawKey = ApiConstants.API_KEY_PREFIX_BASE + "secret-random-payload-123456";
        ApplicationApiKey stored = new ApplicationApiKey(
                app, org, "prod-ingest", "tl_live_secret", TokenHashUtils.sha256Hex(rawKey), null);
        ReflectionTestUtils.setField(stored, "id", UUID.randomUUID());

        when(apiKeyRepository.findByKeyHash(TokenHashUtils.sha256Hex(rawKey))).thenReturn(Optional.of(stored));

        ApplicationApiKeyContext ctx = authService.authenticate(rawKey);

        assertThat(ctx.applicationId()).isEqualTo(appId);
        assertThat(ctx.organizationId()).isEqualTo(orgId);
        assertThat(stored.getLastUsedAt()).isNotNull();
        verify(apiKeyRepository).save(stored);
    }

    @Test
    void rejectsInvalidExpiredRevokedAndInactiveAppKeys() {
        assertThatThrownBy(() -> authService.authenticate("bad-prefix-key"))
                .isInstanceOf(UnauthorizedException.class);

        String expiredRaw = ApiConstants.API_KEY_PREFIX_BASE + "expired-12345";
        ApplicationApiKey expired = new ApplicationApiKey(
                app, org, "old", "tl_live_expire", TokenHashUtils.sha256Hex(expiredRaw),
                Instant.now().minusSeconds(60));
        when(apiKeyRepository.findByKeyHash(TokenHashUtils.sha256Hex(expiredRaw))).thenReturn(Optional.of(expired));
        assertThatThrownBy(() -> authService.authenticate(expiredRaw))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("expired");

        String revokedRaw = ApiConstants.API_KEY_PREFIX_BASE + "revoked-12345";
        ApplicationApiKey revoked = new ApplicationApiKey(
                app, org, "old", "tl_live_revoke", TokenHashUtils.sha256Hex(revokedRaw), null);
        revoked.revoke(Instant.now().minusSeconds(10));
        when(apiKeyRepository.findByKeyHash(TokenHashUtils.sha256Hex(revokedRaw))).thenReturn(Optional.of(revoked));
        assertThatThrownBy(() -> authService.authenticate(revokedRaw))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("revoked");

        String inactiveAppRaw = ApiConstants.API_KEY_PREFIX_BASE + "inactive-12345";
        app.setStatus(ApplicationStatus.INACTIVE);
        ApplicationApiKey validKeyOnInactiveApp = new ApplicationApiKey(
                app, org, "k", "tl_live_inactv", TokenHashUtils.sha256Hex(inactiveAppRaw), null);
        when(apiKeyRepository.findByKeyHash(TokenHashUtils.sha256Hex(inactiveAppRaw)))
                .thenReturn(Optional.of(validKeyOnInactiveApp));
        assertThatThrownBy(() -> authService.authenticate(inactiveAppRaw))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void rotatesKeyByRevokingOldAndIssuingNewPlaintextKey() {
        UUID keyId = UUID.randomUUID();
        ApplicationApiKey existing = new ApplicationApiKey(
                app, org, "primary", "tl_live_old123", "old-hash", null);
        ReflectionTestUtils.setField(existing, "id", keyId);

        when(applicationService.loadOwnedApplication(appId, orgId)).thenReturn(app);
        when(apiKeyRepository.findByIdAndApplicationIdAndOrganizationId(keyId, appId, orgId))
                .thenReturn(Optional.of(existing));
        when(apiKeyRepository.save(any(ApplicationApiKey.class))).thenAnswer(inv -> {
            ApplicationApiKey k = inv.getArgument(0);
            if (k.getId() == null) {
                ReflectionTestUtils.setField(k, "id", UUID.randomUUID());
            }
            return k;
        });

        ApplicationApiKeyCreatedResponse rotated = apiKeyService.rotateApiKey(
                appId, keyId, new RotateApiKeyRequest("primary-v2", null));

        assertThat(existing.getKeyStatus()).isEqualTo(ApiKeyStatus.REVOKED);
        assertThat(existing.getRevokedAt()).isNotNull();
        assertThat(rotated.keyName()).isEqualTo("primary-v2");
        assertThat(rotated.apiKey()).startsWith(ApiConstants.API_KEY_PREFIX_BASE);
    }

    @Test
    void preventsRotatingAlreadyRevokedKeyAndCrossOrgKeyLookup() {
        UUID keyId = UUID.randomUUID();
        ApplicationApiKey revoked = new ApplicationApiKey(
                app, org, "primary", "tl_live_old123", "old-hash", null);
        revoked.revoke(Instant.now());

        when(applicationService.loadOwnedApplication(appId, orgId)).thenReturn(app);
        when(apiKeyRepository.findByIdAndApplicationIdAndOrganizationId(keyId, appId, orgId))
                .thenReturn(Optional.of(revoked));

        assertThatThrownBy(() -> apiKeyService.rotateApiKey(appId, keyId, null))
                .isInstanceOf(BadRequestException.class);

        UUID otherOrgAppId = UUID.randomUUID();
        when(applicationService.loadOwnedApplication(otherOrgAppId, orgId))
                .thenThrow(new ResourceNotFoundException("Application", otherOrgAppId));
        assertThatThrownBy(() -> apiKeyService.listApiKeys(otherOrgAppId))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
