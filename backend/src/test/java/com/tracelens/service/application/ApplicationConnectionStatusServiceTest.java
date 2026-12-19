package com.tracelens.service.application;

import com.tracelens.entity.application.Application;
import com.tracelens.entity.application.ApplicationApiKey;
import com.tracelens.entity.application.ApplicationConnectionState;
import com.tracelens.entity.application.ApplicationStatus;
import com.tracelens.entity.application.ApplicationType;
import com.tracelens.entity.application.EnvironmentType;
import com.tracelens.entity.application.Integration;
import com.tracelens.entity.application.IntegrationStatus;
import com.tracelens.entity.application.IntegrationType;
import com.tracelens.entity.auth.Organization;
import com.tracelens.response.application.ApplicationHealthResponse;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ApplicationConnectionStatusServiceTest {

    private final ApplicationConnectionStatusService service = new ApplicationConnectionStatusService();

    private Application sampleApp(ApplicationStatus status, Instant lastIngestedAt) {
        Organization org = new Organization("Acme");
        ReflectionTestUtils.setField(org, "id", UUID.randomUUID());
        Application app = new Application(
                org, "checkout-api", "Checkout", ApplicationType.BACKEND_SERVICE,
                "Spring Boot", null, EnvironmentType.PRODUCTION, status
        );
        ReflectionTestUtils.setField(app, "id", UUID.randomUUID());
        app.setLastIngestedAt(lastIngestedAt);
        return app;
    }

    @Test
    void reportsConfigurationRequiredWhenActiveWithNoKeysOrIntegrations() {
        Application app = sampleApp(ApplicationStatus.ACTIVE, null);

        ApplicationHealthResponse health = service.evaluate(app, List.of(), List.of());

        assertThat(health.connectionStatus()).isEqualTo(ApplicationConnectionState.CONFIGURATION_REQUIRED);
    }

    @Test
    void doesNotMarkConnectedMerelyBecauseActiveApiKeyExists() {
        Application app = sampleApp(ApplicationStatus.ACTIVE, null);
        ApplicationApiKey key = new ApplicationApiKey(
                app, app.getOrganization(), "prod-key", "tl_live_abc123", "hash", null);

        ApplicationHealthResponse health = service.evaluate(app, List.of(key), List.of());

        assertThat(health.activeApiKeyCount()).isEqualTo(1);
        assertThat(health.connectionStatus()).isEqualTo(ApplicationConnectionState.NOT_CONNECTED);
    }

    @Test
    void reportsConnectedWhenLastIngestedAtIsRecorded() {
        Application app = sampleApp(ApplicationStatus.ACTIVE, Instant.now().minusSeconds(15));
        ApplicationApiKey key = new ApplicationApiKey(
                app, app.getOrganization(), "prod-key", "tl_live_abc123", "hash", null);

        ApplicationHealthResponse health = service.evaluate(app, List.of(key), List.of());

        assertThat(health.connectionStatus()).isEqualTo(ApplicationConnectionState.CONNECTED);
        assertThat(health.lastSuccessfulIngestionAt()).isNotNull();
    }

    @Test
    void reportsConnectionErrorWhenIntegrationHasErrorStatus() {
        Application app = sampleApp(ApplicationStatus.ACTIVE, Instant.now().minusSeconds(30));
        Integration failing = new Integration(
                app, app.getOrganization(), "Loki", IntegrationType.GRAFANA_LOKI, "{}", IntegrationStatus.ERROR);

        ApplicationHealthResponse health = service.evaluate(app, List.of(), List.of(failing));

        assertThat(health.connectionStatus()).isEqualTo(ApplicationConnectionState.CONNECTION_ERROR);
        assertThat(health.errorIntegrationCount()).isEqualTo(1);
    }

    @Test
    void reportsInactiveWhenApplicationIsNotActive() {
        Application app = sampleApp(ApplicationStatus.INACTIVE, Instant.now());

        ApplicationHealthResponse health = service.evaluate(app, List.of(), List.of());

        assertThat(health.connectionStatus()).isEqualTo(ApplicationConnectionState.INACTIVE);
    }
}
