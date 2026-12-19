package com.tracelens.service.application;

import com.tracelens.commons.exception.BadRequestException;
import com.tracelens.commons.exception.ConflictException;
import com.tracelens.commons.exception.ResourceNotFoundException;
import com.tracelens.entity.application.Application;
import com.tracelens.entity.application.ApplicationConnectionState;
import com.tracelens.entity.application.ApplicationStatus;
import com.tracelens.entity.application.ApplicationType;
import com.tracelens.entity.application.EnvironmentType;
import com.tracelens.entity.auth.Organization;
import com.tracelens.entity.auth.Role;
import com.tracelens.entity.auth.RoleName;
import com.tracelens.entity.user.AccountStatus;
import com.tracelens.entity.user.User;
import com.tracelens.repository.application.ApplicationApiKeyRepository;
import com.tracelens.repository.application.ApplicationRepository;
import com.tracelens.repository.application.IntegrationRepository;
import com.tracelens.repository.auth.OrganizationRepository;
import com.tracelens.request.application.CreateApplicationRequest;
import com.tracelens.request.application.UpdateApplicationRequest;
import com.tracelens.request.application.UpdateApplicationStatusRequest;
import com.tracelens.response.PagedResponse;
import com.tracelens.response.application.ApplicationResponse;
import com.tracelens.security.principal.OrganizationAccessValidator;
import com.tracelens.security.principal.UserPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ApplicationServiceTest {

    @Mock
    private ApplicationRepository applicationRepository;
    @Mock
    private ApplicationApiKeyRepository apiKeyRepository;
    @Mock
    private IntegrationRepository integrationRepository;
    @Mock
    private OrganizationRepository organizationRepository;

    private ApplicationService applicationService;
    private Organization orgA;
    private UUID orgAId;

    @BeforeEach
    void setUp() {
        applicationService = new ApplicationService(
                applicationRepository,
                apiKeyRepository,
                integrationRepository,
                organizationRepository,
                new OrganizationAccessValidator(),
                new ApplicationConnectionStatusService()
        );

        orgAId = UUID.randomUUID();
        orgA = new Organization("Org A");
        ReflectionTestUtils.setField(orgA, "id", orgAId);
        User adminA = new User(orgA, "Admin A", "admin@orga.io", "hash", AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(adminA, "id", UUID.randomUUID());
        adminA.assignSingleRole(new Role(RoleName.ADMIN));
        UserPrincipal principal = UserPrincipal.from(adminA);

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void registersApplicationInAuthenticatedOrganization() {
        when(applicationRepository.existsByOrganizationIdAndNameIgnoreCaseAndEnvironmentAndStatusNot(
                orgAId, "checkout-api", EnvironmentType.PRODUCTION, ApplicationStatus.ARCHIVED))
                .thenReturn(false);
        when(organizationRepository.findById(orgAId)).thenReturn(Optional.of(orgA));
        when(applicationRepository.save(any(Application.class))).thenAnswer(inv -> {
            Application app = inv.getArgument(0);
            ReflectionTestUtils.setField(app, "id", UUID.randomUUID());
            return app;
        });

        ApplicationResponse created = applicationService.createApplication(new CreateApplicationRequest(
                "checkout-api", "Handles checkout", ApplicationType.BACKEND_SERVICE,
                "Java / Spring Boot", "https://checkout.acme.io", EnvironmentType.PRODUCTION
        ));

        assertThat(created.organizationId()).isEqualTo(orgAId);
        assertThat(created.status()).isEqualTo(ApplicationStatus.ACTIVE);
        assertThat(created.connectionStatus()).isEqualTo(ApplicationConnectionState.CONFIGURATION_REQUIRED);
    }

    @Test
    void rejectsDuplicateApplicationInSameEnvironment() {
        when(applicationRepository.existsByOrganizationIdAndNameIgnoreCaseAndEnvironmentAndStatusNot(
                orgAId, "checkout-api", EnvironmentType.PRODUCTION, ApplicationStatus.ARCHIVED))
                .thenReturn(true);

        assertThatThrownBy(() -> applicationService.createApplication(new CreateApplicationRequest(
                "checkout-api", null, ApplicationType.BACKEND_SERVICE,
                "Spring Boot", null, EnvironmentType.PRODUCTION
        ))).isInstanceOf(ConflictException.class);
    }

    @Test
    void listsApplicationsScopedToOrganization() {
        Application app = new Application(
                orgA, "checkout-api", null, ApplicationType.BACKEND_SERVICE,
                "Java", null, EnvironmentType.PRODUCTION, ApplicationStatus.ACTIVE);
        UUID appId = UUID.randomUUID();
        ReflectionTestUtils.setField(app, "id", appId);

        when(applicationRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(app)));
        when(apiKeyRepository.findAllByApplicationIdAndOrganizationIdOrderByCreatedAtDesc(appId, orgAId))
                .thenReturn(List.of());
        when(integrationRepository.findAllByApplicationIdAndOrganizationIdOrderByCreatedAtDesc(appId, orgAId))
                .thenReturn(List.of());

        PagedResponse<ApplicationResponse> page = applicationService.listApplications(null, null, null, 0, 20);

        assertThat(page.content()).hasSize(1);
        assertThat(page.content().get(0).name()).isEqualTo("checkout-api");
    }

    @Test
    void rejectsUpdatingArchivedApplication() {
        UUID appId = UUID.randomUUID();
        Application archived = new Application(
                orgA, "legacy-app", null, ApplicationType.OTHER,
                "Node", null, EnvironmentType.STAGING, ApplicationStatus.ARCHIVED);
        ReflectionTestUtils.setField(archived, "id", appId);

        when(applicationRepository.findByIdAndOrganizationId(appId, orgAId)).thenReturn(Optional.of(archived));

        assertThatThrownBy(() -> applicationService.updateApplication(appId, new UpdateApplicationRequest(
                "legacy-app", null, ApplicationType.OTHER, "Node", null, EnvironmentType.STAGING
        ))).isInstanceOf(BadRequestException.class);
    }

    @Test
    void archivingApplicationRevokesActiveApiKeys() {
        UUID appId = UUID.randomUUID();
        Application active = new Application(
                orgA, "checkout-api", null, ApplicationType.BACKEND_SERVICE,
                "Spring Boot", null, EnvironmentType.PRODUCTION, ApplicationStatus.ACTIVE);
        ReflectionTestUtils.setField(active, "id", appId);

        when(applicationRepository.findByIdAndOrganizationId(appId, orgAId)).thenReturn(Optional.of(active));
        when(integrationRepository.findAllByApplicationIdAndOrganizationIdOrderByCreatedAtDesc(appId, orgAId))
                .thenReturn(List.of());
        when(apiKeyRepository.findAllByApplicationIdAndOrganizationIdOrderByCreatedAtDesc(appId, orgAId))
                .thenReturn(List.of());
        when(applicationRepository.save(any(Application.class))).thenAnswer(inv -> inv.getArgument(0));

        ApplicationResponse updated = applicationService.updateApplicationStatus(
                appId, new UpdateApplicationStatusRequest(ApplicationStatus.ARCHIVED));

        assertThat(updated.status()).isEqualTo(ApplicationStatus.ARCHIVED);
        verify(apiKeyRepository).revokeAllActiveByApplicationIdAndOrganizationId(eq(appId), eq(orgAId), any());
    }

    @Test
    void safeDeleteArchivesWhenApiKeysOrIntegrationsExist() {
        UUID appId = UUID.randomUUID();
        Application app = new Application(
                orgA, "checkout-api", null, ApplicationType.BACKEND_SERVICE,
                "Spring Boot", null, EnvironmentType.PRODUCTION, ApplicationStatus.ACTIVE);
        ReflectionTestUtils.setField(app, "id", appId);

        when(applicationRepository.findByIdAndOrganizationId(appId, orgAId)).thenReturn(Optional.of(app));
        when(apiKeyRepository.existsByApplicationId(appId)).thenReturn(true);
        when(integrationRepository.findAllByApplicationIdAndOrganizationIdOrderByCreatedAtDesc(appId, orgAId))
                .thenReturn(List.of());
        when(apiKeyRepository.findAllByApplicationIdAndOrganizationIdOrderByCreatedAtDesc(appId, orgAId))
                .thenReturn(List.of());
        when(applicationRepository.save(any(Application.class))).thenAnswer(inv -> inv.getArgument(0));

        ApplicationResponse result = applicationService.deleteOrArchiveApplication(appId);

        assertThat(result).isNotNull();
        assertThat(result.status()).isEqualTo(ApplicationStatus.ARCHIVED);
        verify(applicationRepository, never()).delete(any(Application.class));
    }

    @Test
    void throwsResourceNotFoundForMissingOrCrossOrgApplicationWithoutLeakingExistence() {
        UUID unknownOrOtherOrgId = UUID.randomUUID();
        when(applicationRepository.findByIdAndOrganizationId(unknownOrOtherOrgId, orgAId))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> applicationService.getApplication(unknownOrOtherOrgId))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
