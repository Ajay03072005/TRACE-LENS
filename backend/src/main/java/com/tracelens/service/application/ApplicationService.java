package com.tracelens.service.application;

import com.tracelens.commons.exception.BadRequestException;
import com.tracelens.commons.exception.ConflictException;
import com.tracelens.commons.exception.ResourceNotFoundException;
import com.tracelens.commons.util.PaginationUtils;
import com.tracelens.entity.application.ApiKeyStatus;
import com.tracelens.entity.application.Application;
import com.tracelens.entity.application.ApplicationApiKey;
import com.tracelens.entity.application.ApplicationStatus;
import com.tracelens.entity.application.EnvironmentType;
import com.tracelens.entity.application.Integration;
import com.tracelens.entity.application.IntegrationStatus;
import com.tracelens.entity.auth.Organization;
import com.tracelens.repository.application.ApplicationApiKeyRepository;
import com.tracelens.repository.application.ApplicationRepository;
import com.tracelens.repository.application.IntegrationRepository;
import com.tracelens.repository.auth.OrganizationRepository;
import com.tracelens.request.application.CreateApplicationRequest;
import com.tracelens.request.application.UpdateApplicationRequest;
import com.tracelens.request.application.UpdateApplicationStatusRequest;
import com.tracelens.response.PagedResponse;
import com.tracelens.response.application.ApplicationActivityResponse;
import com.tracelens.response.application.ApplicationActivityResponse.ActivityEvent;
import com.tracelens.response.application.ApplicationHealthResponse;
import com.tracelens.response.application.ApplicationResponse;
import com.tracelens.security.principal.OrganizationAccessValidator;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Organization-isolated application lifecycle, archival, health, and activity service.
 */
@Service
public class ApplicationService {

    private final ApplicationRepository applicationRepository;
    private final ApplicationApiKeyRepository apiKeyRepository;
    private final IntegrationRepository integrationRepository;
    private final OrganizationRepository organizationRepository;
    private final OrganizationAccessValidator organizationAccessValidator;
    private final ApplicationConnectionStatusService connectionStatusService;

    public ApplicationService(
            ApplicationRepository applicationRepository,
            ApplicationApiKeyRepository apiKeyRepository,
            IntegrationRepository integrationRepository,
            OrganizationRepository organizationRepository,
            OrganizationAccessValidator organizationAccessValidator,
            ApplicationConnectionStatusService connectionStatusService
    ) {
        this.applicationRepository = applicationRepository;
        this.apiKeyRepository = apiKeyRepository;
        this.integrationRepository = integrationRepository;
        this.organizationRepository = organizationRepository;
        this.organizationAccessValidator = organizationAccessValidator;
        this.connectionStatusService = connectionStatusService;
    }

    @Transactional
    public ApplicationResponse createApplication(CreateApplicationRequest request) {
        UUID organizationId = organizationAccessValidator.currentOrganizationId();
        String trimmedName = request.name().trim();

        if (applicationRepository.existsByOrganizationIdAndNameIgnoreCaseAndEnvironmentAndStatusNot(
                organizationId, trimmedName, request.environment(), ApplicationStatus.ARCHIVED)) {
            throw new ConflictException(
                    "An active or inactive application with this name already exists in environment " + request.environment());
        }

        Organization organization = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization", organizationId));

        Application application = new Application(
                organization,
                trimmedName,
                normalizeNullable(request.description()),
                request.applicationType(),
                request.technologyStack().trim(),
                normalizeNullable(request.applicationUrl()),
                request.environment(),
                ApplicationStatus.ACTIVE
        );

        Application saved = applicationRepository.save(application);
        return toApplicationResponse(saved, List.of(), List.of());
    }

    @Transactional(readOnly = true)
    public PagedResponse<ApplicationResponse> listApplications(
            ApplicationStatus status,
            EnvironmentType environment,
            String search,
            Integer page,
            Integer size
    ) {
        UUID organizationId = organizationAccessValidator.currentOrganizationId();
        Pageable pageable = PaginationUtils.toPageable(page, size, Sort.by("createdAt").descending());

        Specification<Application> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("organization").get("id"), organizationId));
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (environment != null) {
                predicates.add(cb.equal(root.get("environment"), environment));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern),
                        cb.like(cb.lower(root.get("technologyStack")), pattern)
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<ApplicationResponse> mapped = applicationRepository.findAll(spec, pageable)
                .map(app -> toApplicationResponse(
                        app,
                        apiKeyRepository.findAllByApplicationIdAndOrganizationIdOrderByCreatedAtDesc(app.getId(), organizationId),
                        integrationRepository.findAllByApplicationIdAndOrganizationIdOrderByCreatedAtDesc(app.getId(), organizationId)
                ));
        return PagedResponse.from(mapped);
    }

    @Transactional(readOnly = true)
    public ApplicationResponse getApplication(UUID applicationId) {
        UUID organizationId = organizationAccessValidator.currentOrganizationId();
        Application application = loadOwnedApplication(applicationId, organizationId);
        List<ApplicationApiKey> keys = apiKeyRepository
                .findAllByApplicationIdAndOrganizationIdOrderByCreatedAtDesc(applicationId, organizationId);
        List<Integration> integrations = integrationRepository
                .findAllByApplicationIdAndOrganizationIdOrderByCreatedAtDesc(applicationId, organizationId);
        return toApplicationResponse(application, keys, integrations);
    }

    @Transactional
    public ApplicationResponse updateApplication(UUID applicationId, UpdateApplicationRequest request) {
        UUID organizationId = organizationAccessValidator.currentOrganizationId();
        Application application = loadOwnedApplication(applicationId, organizationId);
        if (application.getStatus() == ApplicationStatus.ARCHIVED) {
            throw new BadRequestException("Archived applications cannot be edited. Reactivate first.");
        }

        String trimmedName = request.name().trim();
        if (applicationRepository.existsByOrganizationIdAndNameIgnoreCaseAndEnvironmentAndStatusNotAndIdNot(
                organizationId, trimmedName, request.environment(), ApplicationStatus.ARCHIVED, applicationId)) {
            throw new ConflictException(
                    "Another application with this name already exists in environment " + request.environment());
        }

        application.setName(trimmedName);
        application.setDescription(normalizeNullable(request.description()));
        application.setApplicationType(request.applicationType());
        application.setTechnologyStack(request.technologyStack().trim());
        application.setApplicationUrl(normalizeNullable(request.applicationUrl()));
        application.setEnvironment(request.environment());

        Application saved = applicationRepository.save(application);
        return toApplicationResponse(
                saved,
                apiKeyRepository.findAllByApplicationIdAndOrganizationIdOrderByCreatedAtDesc(applicationId, organizationId),
                integrationRepository.findAllByApplicationIdAndOrganizationIdOrderByCreatedAtDesc(applicationId, organizationId)
        );
    }

    @Transactional
    public ApplicationResponse updateApplicationStatus(
            UUID applicationId,
            UpdateApplicationStatusRequest request
    ) {
        UUID organizationId = organizationAccessValidator.currentOrganizationId();
        Application application = loadOwnedApplication(applicationId, organizationId);

        if (request.status() == ApplicationStatus.ARCHIVED && application.getStatus() != ApplicationStatus.ARCHIVED) {
            archiveDependents(applicationId, organizationId);
        }

        application.setStatus(request.status());
        Application saved = applicationRepository.save(application);
        return toApplicationResponse(
                saved,
                apiKeyRepository.findAllByApplicationIdAndOrganizationIdOrderByCreatedAtDesc(applicationId, organizationId),
                integrationRepository.findAllByApplicationIdAndOrganizationIdOrderByCreatedAtDesc(applicationId, organizationId)
        );
    }

    @Transactional
    public ApplicationResponse deleteOrArchiveApplication(UUID applicationId) {
        UUID organizationId = organizationAccessValidator.currentOrganizationId();
        Application application = loadOwnedApplication(applicationId, organizationId);

        boolean hasHistory = application.getLastIngestedAt() != null
                || apiKeyRepository.existsByApplicationId(applicationId)
                || integrationRepository.existsByApplicationId(applicationId);

        if (hasHistory) {
            archiveDependents(applicationId, organizationId);
            application.setStatus(ApplicationStatus.ARCHIVED);
            Application archived = applicationRepository.save(application);
            return toApplicationResponse(
                    archived,
                    apiKeyRepository.findAllByApplicationIdAndOrganizationIdOrderByCreatedAtDesc(applicationId, organizationId),
                    integrationRepository.findAllByApplicationIdAndOrganizationIdOrderByCreatedAtDesc(applicationId, organizationId)
            );
        }

        applicationRepository.delete(application);
        return null;
    }

    @Transactional(readOnly = true)
    public ApplicationHealthResponse getApplicationHealth(UUID applicationId) {
        UUID organizationId = organizationAccessValidator.currentOrganizationId();
        Application application = loadOwnedApplication(applicationId, organizationId);
        List<ApplicationApiKey> keys = apiKeyRepository
                .findAllByApplicationIdAndOrganizationIdOrderByCreatedAtDesc(applicationId, organizationId);
        List<Integration> integrations = integrationRepository
                .findAllByApplicationIdAndOrganizationIdOrderByCreatedAtDesc(applicationId, organizationId);
        return connectionStatusService.evaluate(application, keys, integrations);
    }

    @Transactional(readOnly = true)
    public ApplicationActivityResponse getApplicationActivity(UUID applicationId) {
        UUID organizationId = organizationAccessValidator.currentOrganizationId();
        Application application = loadOwnedApplication(applicationId, organizationId);
        List<ApplicationApiKey> keys = apiKeyRepository
                .findAllByApplicationIdAndOrganizationIdOrderByCreatedAtDesc(applicationId, organizationId);
        List<Integration> integrations = integrationRepository
                .findAllByApplicationIdAndOrganizationIdOrderByCreatedAtDesc(applicationId, organizationId);

        ApplicationHealthResponse health = connectionStatusService.evaluate(application, keys, integrations);

        Instant lastKeyUse = keys.stream()
                .map(ApplicationApiKey::getLastUsedAt)
                .filter(Objects::nonNull)
                .max(Comparator.naturalOrder())
                .orElse(null);

        Instant lastIntegrationConnect = integrations.stream()
                .map(Integration::getLastConnectedAt)
                .filter(Objects::nonNull)
                .max(Comparator.naturalOrder())
                .orElse(null);

        List<ActivityEvent> events = new ArrayList<>();
        events.add(new ActivityEvent("APPLICATION", "REGISTERED",
                application.getName() + " (" + application.getEnvironment() + ")", application.getCreatedAt()));

        if (application.getLastIngestedAt() != null) {
            events.add(new ActivityEvent("INGESTION", "LAST_INGESTION",
                    "Authenticated telemetry received", application.getLastIngestedAt()));
        }

        for (ApplicationApiKey key : keys) {
            events.add(new ActivityEvent("API_KEY", "KEY_CREATED",
                    key.getKeyName() + " (" + key.getKeyPrefix() + "...)", key.getCreatedAt()));
            if (key.getLastUsedAt() != null) {
                events.add(new ActivityEvent("API_KEY", "KEY_USED",
                        key.getKeyName() + " (" + key.getKeyPrefix() + "...)", key.getLastUsedAt()));
            }
            if (key.getRevokedAt() != null) {
                events.add(new ActivityEvent("API_KEY", "KEY_REVOKED",
                        key.getKeyName() + " (" + key.getKeyPrefix() + "...)", key.getRevokedAt()));
            }
        }

        for (Integration integration : integrations) {
            events.add(new ActivityEvent("INTEGRATION", "INTEGRATION_" + integration.getStatus().name(),
                    integration.getIntegrationName() + " (" + integration.getIntegrationType() + ")",
                    integration.getUpdatedAt()));
        }

        List<ActivityEvent> sorted = events.stream()
                .filter(e -> e.timestamp() != null)
                .sorted(Comparator.comparing(ActivityEvent::timestamp).reversed())
                .limit(25)
                .toList();

        return new ApplicationActivityResponse(
                application.getId(),
                health.connectionStatus(),
                application.getLastIngestedAt(),
                lastKeyUse,
                lastIntegrationConnect,
                sorted
        );
    }

    public Application loadOwnedApplication(UUID applicationId, UUID organizationId) {
        return applicationRepository.findByIdAndOrganizationId(applicationId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Application", applicationId));
    }

    private void archiveDependents(UUID applicationId, UUID organizationId) {
        Instant now = Instant.now();
        apiKeyRepository.revokeAllActiveByApplicationIdAndOrganizationId(applicationId, organizationId, now);
        List<Integration> integrations = integrationRepository
                .findAllByApplicationIdAndOrganizationIdOrderByCreatedAtDesc(applicationId, organizationId);
        for (Integration integration : integrations) {
            if (integration.getStatus() != IntegrationStatus.DISABLED) {
                integration.setStatus(IntegrationStatus.DISABLED);
                integrationRepository.save(integration);
            }
        }
    }

    private ApplicationResponse toApplicationResponse(
            Application application,
            List<ApplicationApiKey> keys,
            List<Integration> integrations
    ) {
        ApplicationHealthResponse health = connectionStatusService.evaluate(application, keys, integrations);
        int activeKeyCount = (int) keys.stream()
                .filter(k -> k.resolveEffectiveStatus(health.evaluatedAt()) == ApiKeyStatus.ACTIVE)
                .count();
        return ApplicationResponse.from(
                application,
                health.connectionStatus(),
                activeKeyCount,
                integrations.size()
        );
    }

    private String normalizeNullable(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
