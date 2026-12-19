package com.tracelens.service.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tracelens.commons.config.AppProperties;
import com.tracelens.commons.exception.BadRequestException;
import com.tracelens.commons.exception.ResourceNotFoundException;
import com.tracelens.entity.application.Application;
import com.tracelens.entity.application.ApplicationStatus;
import com.tracelens.entity.application.ApplicationType;
import com.tracelens.entity.application.EnvironmentType;
import com.tracelens.entity.application.Integration;
import com.tracelens.entity.application.IntegrationStatus;
import com.tracelens.entity.application.IntegrationType;
import com.tracelens.entity.auth.Organization;
import com.tracelens.entity.auth.Role;
import com.tracelens.entity.auth.RoleName;
import com.tracelens.entity.user.AccountStatus;
import com.tracelens.entity.user.User;
import com.tracelens.repository.application.IntegrationRepository;
import com.tracelens.request.application.CreateIntegrationRequest;
import com.tracelens.request.application.UpdateIntegrationRequest;
import com.tracelens.request.application.UpdateIntegrationStatusRequest;
import com.tracelens.response.application.IntegrationResponse;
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

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IntegrationServiceTest {

    @Mock
    private IntegrationRepository integrationRepository;
    @Mock
    private ApplicationService applicationService;

    private IntegrationSecretCipher secretCipher;
    private IntegrationService integrationService;
    private Organization org;
    private UUID orgId;
    private Application app;
    private UUID appId;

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
                        new AppProperties.Security.Integration("unit-test-integration-encryption-key-32-bytes")
                ),
                null
        );
        secretCipher = new IntegrationSecretCipher(props, new ObjectMapper());
        integrationService = new IntegrationService(
                integrationRepository,
                applicationService,
                new OrganizationAccessValidator(),
                secretCipher
        );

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
    void encryptsSecretsAtRestAndMasksThemInResponses() {
        when(applicationService.loadOwnedApplication(appId, orgId)).thenReturn(app);
        when(integrationRepository.existsByApplicationIdAndIntegrationNameIgnoreCase(appId, "Loki Prod"))
                .thenReturn(false);
        when(integrationRepository.save(any(Integration.class))).thenAnswer(inv -> {
            Integration i = inv.getArgument(0);
            ReflectionTestUtils.setField(i, "id", UUID.randomUUID());
            return i;
        });

        IntegrationResponse created = integrationService.createIntegration(appId, new CreateIntegrationRequest(
                "Loki Prod",
                IntegrationType.GRAFANA_LOKI,
                Map.of("endpointUrl", "https://logs.acme.io/loki", "bearerToken", "super-secret-loki-token")
        ));

        assertThat(created.status()).isEqualTo(IntegrationStatus.CONFIGURED);
        assertThat(created.configuration().get("endpointUrl")).isEqualTo("https://logs.acme.io/loki");
        assertThat(created.configuration().get("bearerToken")).isEqualTo(IntegrationSecretCipher.MASKED_VALUE);

        ArgumentCaptor<Integration> savedCaptor = ArgumentCaptor.forClass(Integration.class);
        verify(integrationRepository).save(savedCaptor.capture());
        String storedJson = savedCaptor.getValue().getConfiguration();

        assertThat(storedJson).doesNotContain("super-secret-loki-token");
        assertThat(storedJson).contains("__enc");
        assertThat(secretCipher.decryptForAdapter(storedJson).get("bearerToken"))
                .isEqualTo("super-secret-loki-token");
    }

    @Test
    void preservesExistingEncryptedSecretWhenMaskedPlaceholderIsSubmittedOnUpdate() {
        UUID integrationId = UUID.randomUUID();
        String initialStored = secretCipher.encryptAndSerialize(
                Map.of("endpointUrl", "https://es.acme.io", "indexPattern", "logs-*", "apiKey", "es-secret-999"),
                null
        );
        Integration existing = new Integration(
                app, org, "ES Prod", IntegrationType.ELASTICSEARCH, initialStored, IntegrationStatus.CONFIGURED);
        ReflectionTestUtils.setField(existing, "id", integrationId);

        when(applicationService.loadOwnedApplication(appId, orgId)).thenReturn(app);
        when(integrationRepository.findByIdAndApplicationIdAndOrganizationId(integrationId, appId, orgId))
                .thenReturn(Optional.of(existing));
        when(integrationRepository.existsByApplicationIdAndIntegrationNameIgnoreCaseAndIdNot(
                appId, "ES Prod Updated", integrationId)).thenReturn(false);
        when(integrationRepository.save(any(Integration.class))).thenAnswer(inv -> inv.getArgument(0));

        IntegrationResponse updated = integrationService.updateIntegration(
                appId,
                integrationId,
                new UpdateIntegrationRequest(
                        "ES Prod Updated",
                        Map.of(
                                "endpointUrl", "https://es2.acme.io",
                                "indexPattern", "app-logs-*",
                                "apiKey", IntegrationSecretCipher.MASKED_VALUE
                        )
                )
        );

        assertThat(updated.integrationName()).isEqualTo("ES Prod Updated");
        assertThat(secretCipher.decryptForAdapter(existing.getConfiguration()).get("apiKey"))
                .isEqualTo("es-secret-999");
    }

    @Test
    void rejectsInvalidIntegrationConfigAndManualConnectedStatus() {
        when(applicationService.loadOwnedApplication(appId, orgId)).thenReturn(app);

        assertThatThrownBy(() -> integrationService.createIntegration(appId, new CreateIntegrationRequest(
                "Bad OTel",
                IntegrationType.OPENTELEMETRY,
                Map.of("endpoint", "ftp://invalid-scheme")
        ))).isInstanceOf(BadRequestException.class);

        assertThatThrownBy(() -> integrationService.updateIntegrationStatus(
                appId, UUID.randomUUID(), new UpdateIntegrationStatusRequest(IntegrationStatus.CONNECTED)))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void allowsValidIntegrationStatusTransitionAndBlocksCrossOrgAccess() {
        UUID integrationId = UUID.randomUUID();
        Integration existing = new Integration(
                app, org, "REST", IntegrationType.REST_API, "{\"format\":\"json\"}", IntegrationStatus.CONFIGURED);
        ReflectionTestUtils.setField(existing, "id", integrationId);

        when(applicationService.loadOwnedApplication(appId, orgId)).thenReturn(app);
        when(integrationRepository.findByIdAndApplicationIdAndOrganizationId(integrationId, appId, orgId))
                .thenReturn(Optional.of(existing));
        when(integrationRepository.save(any(Integration.class))).thenAnswer(inv -> inv.getArgument(0));

        IntegrationResponse updated = integrationService.updateIntegrationStatus(
                appId, integrationId, new UpdateIntegrationStatusRequest(IntegrationStatus.DISABLED));
        assertThat(updated.status()).isEqualTo(IntegrationStatus.DISABLED);

        UUID otherOrgAppId = UUID.randomUUID();
        when(applicationService.loadOwnedApplication(otherOrgAppId, orgId))
                .thenThrow(new ResourceNotFoundException("Application", otherOrgAppId));
        assertThatThrownBy(() -> integrationService.listIntegrations(otherOrgAppId, 0, 20))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
