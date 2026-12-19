package com.tracelens.service.application;

import com.tracelens.commons.exception.BadRequestException;
import com.tracelens.commons.exception.ConflictException;
import com.tracelens.commons.exception.ResourceNotFoundException;
import com.tracelens.commons.util.PaginationUtils;
import com.tracelens.entity.application.Application;
import com.tracelens.entity.application.ApplicationStatus;
import com.tracelens.entity.application.Integration;
import com.tracelens.entity.application.IntegrationStatus;
import com.tracelens.entity.application.IntegrationType;
import com.tracelens.repository.application.IntegrationRepository;
import com.tracelens.request.application.CreateIntegrationRequest;
import com.tracelens.request.application.UpdateIntegrationRequest;
import com.tracelens.request.application.UpdateIntegrationStatusRequest;
import com.tracelens.response.PagedResponse;
import com.tracelens.response.application.IntegrationResponse;
import com.tracelens.security.principal.OrganizationAccessValidator;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

/**
 * Manages application integration registration, type-specific configuration validation,
 * AES-GCM credential encryption at rest, and lifecycle status transitions.
 */
@Service
public class IntegrationService {

    private final IntegrationRepository integrationRepository;
    private final ApplicationService applicationService;
    private final OrganizationAccessValidator organizationAccessValidator;
    private final IntegrationSecretCipher secretCipher;

    public IntegrationService(
            IntegrationRepository integrationRepository,
            ApplicationService applicationService,
            OrganizationAccessValidator organizationAccessValidator,
            IntegrationSecretCipher secretCipher
    ) {
        this.integrationRepository = integrationRepository;
        this.applicationService = applicationService;
        this.organizationAccessValidator = organizationAccessValidator;
        this.secretCipher = secretCipher;
    }

    @Transactional
    public IntegrationResponse createIntegration(UUID applicationId, CreateIntegrationRequest request) {
        UUID organizationId = organizationAccessValidator.currentOrganizationId();
        Application application = applicationService.loadOwnedApplication(applicationId, organizationId);
        if (application.getStatus() == ApplicationStatus.ARCHIVED) {
            throw new BadRequestException("Cannot add integrations to an archived application");
        }

        String trimmedName = request.integrationName().trim();
        if (integrationRepository.existsByApplicationIdAndIntegrationNameIgnoreCase(applicationId, trimmedName)) {
            throw new ConflictException("An integration with this name already exists for the application");
        }

        validateConfiguration(request.integrationType(), request.configuration());
        String encryptedConfig = secretCipher.encryptAndSerialize(request.configuration(), null);

        Integration integration = new Integration(
                application,
                application.getOrganization(),
                trimmedName,
                request.integrationType(),
                encryptedConfig,
                IntegrationStatus.CONFIGURED
        );
        Integration saved = integrationRepository.save(integration);
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public PagedResponse<IntegrationResponse> listIntegrations(
            UUID applicationId,
            Integer page,
            Integer size
    ) {
        UUID organizationId = organizationAccessValidator.currentOrganizationId();
        applicationService.loadOwnedApplication(applicationId, organizationId);

        Pageable pageable = PaginationUtils.toPageable(page, size, Sort.by("createdAt").descending());
        Page<IntegrationResponse> mapped = integrationRepository
                .findAllByApplicationIdAndOrganizationId(applicationId, organizationId, pageable)
                .map(this::toResponse);
        return PagedResponse.from(mapped);
    }

    @Transactional(readOnly = true)
    public IntegrationResponse getIntegration(UUID applicationId, UUID integrationId) {
        UUID organizationId = organizationAccessValidator.currentOrganizationId();
        applicationService.loadOwnedApplication(applicationId, organizationId);

        Integration integration = loadOwnedIntegration(integrationId, applicationId, organizationId);
        return toResponse(integration);
    }

    @Transactional
    public IntegrationResponse updateIntegration(
            UUID applicationId,
            UUID integrationId,
            UpdateIntegrationRequest request
    ) {
        UUID organizationId = organizationAccessValidator.currentOrganizationId();
        applicationService.loadOwnedApplication(applicationId, organizationId);

        Integration integration = loadOwnedIntegration(integrationId, applicationId, organizationId);
        String trimmedName = request.integrationName().trim();
        if (integrationRepository.existsByApplicationIdAndIntegrationNameIgnoreCaseAndIdNot(
                applicationId, trimmedName, integrationId)) {
            throw new ConflictException("Another integration with this name already exists for the application");
        }

        validateConfiguration(integration.getIntegrationType(), request.configuration());
        String encryptedConfig = secretCipher.encryptAndSerialize(
                request.configuration(),
                integration.getConfiguration()
        );

        integration.setIntegrationName(trimmedName);
        integration.setConfiguration(encryptedConfig);
        return toResponse(integrationRepository.save(integration));
    }

    @Transactional
    public IntegrationResponse updateIntegrationStatus(
            UUID applicationId,
            UUID integrationId,
            UpdateIntegrationStatusRequest request
    ) {
        UUID organizationId = organizationAccessValidator.currentOrganizationId();
        applicationService.loadOwnedApplication(applicationId, organizationId);

        if (request.status() == IntegrationStatus.CONNECTED) {
            throw new BadRequestException(
                    "Integration status CONNECTED can only be set after verified ingestion or health probes");
        }

        Integration integration = loadOwnedIntegration(integrationId, applicationId, organizationId);
        integration.setStatus(request.status());
        return toResponse(integrationRepository.save(integration));
    }

    @Transactional
    public void deleteIntegration(UUID applicationId, UUID integrationId) {
        UUID organizationId = organizationAccessValidator.currentOrganizationId();
        applicationService.loadOwnedApplication(applicationId, organizationId);

        Integration integration = loadOwnedIntegration(integrationId, applicationId, organizationId);
        integrationRepository.delete(integration);
    }

    private void validateConfiguration(IntegrationType type, Map<String, Object> config) {
        if (config == null || config.isEmpty()) {
            throw new BadRequestException("Integration configuration must not be empty");
        }
        switch (type) {
            case OPENTELEMETRY -> {
                String endpoint = requireNonBlankString(config, "endpoint");
                if (!endpoint.startsWith("http://") && !endpoint.startsWith("https://")
                        && !endpoint.startsWith("grpc://")) {
                    throw new BadRequestException("OpenTelemetry endpoint must start with http://, https://, or grpc://");
                }
            }
            case GRAFANA_LOKI -> requireHttpUrl(config, "endpointUrl", "Grafana Loki endpointUrl");
            case ELASTICSEARCH -> {
                requireHttpUrl(config, "endpointUrl", "Elasticsearch endpointUrl");
                requireNonBlankString(config, "indexPattern");
            }
            case FILE_INGESTION -> requireNonBlankString(config, "sourcePath");
            case REST_API -> {
                Object endpoint = config.get("endpoint");
                if (endpoint != null && (!(endpoint instanceof String s)
                        || (!s.isBlank() && !s.startsWith("http://") && !s.startsWith("https://")))) {
                    throw new BadRequestException("REST API endpoint must start with http:// or https://");
                }
            }
        }
    }

    private String requireNonBlankString(Map<String, Object> config, String field) {
        Object value = config.get(field);
        if (!(value instanceof String str) || str.isBlank()) {
            throw new BadRequestException("Integration configuration requires non-blank '" + field + "'");
        }
        return str.trim();
    }

    private void requireHttpUrl(Map<String, Object> config, String field, String label) {
        String url = requireNonBlankString(config, field);
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            throw new BadRequestException(label + " must start with http:// or https://");
        }
    }

    private Integration loadOwnedIntegration(UUID integrationId, UUID applicationId, UUID organizationId) {
        return integrationRepository.findByIdAndApplicationIdAndOrganizationId(
                        integrationId, applicationId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Integration", integrationId));
    }

    private IntegrationResponse toResponse(Integration integration) {
        Map<String, Object> sanitized = secretCipher.sanitizeForResponse(integration.getConfiguration());
        return IntegrationResponse.from(integration, sanitized);
    }
}
