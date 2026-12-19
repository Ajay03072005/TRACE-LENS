package com.tracelens.controller.application;

import com.tracelens.commons.config.AppProperties;
import com.tracelens.commons.config.CorsConfig;
import com.tracelens.commons.constants.ApiConstants;
import com.tracelens.commons.exception.GlobalExceptionHandler;
import com.tracelens.commons.util.RequestCorrelationFilter;
import com.tracelens.entity.application.ApiKeyStatus;
import com.tracelens.entity.application.ApplicationConnectionState;
import com.tracelens.entity.application.ApplicationStatus;
import com.tracelens.entity.application.ApplicationType;
import com.tracelens.entity.application.EnvironmentType;
import com.tracelens.entity.application.IntegrationStatus;
import com.tracelens.entity.application.IntegrationType;
import com.tracelens.entity.auth.RoleName;
import com.tracelens.entity.user.AccountStatus;
import com.tracelens.response.PagedResponse;
import com.tracelens.response.application.ApplicationApiKeyCreatedResponse;
import com.tracelens.response.application.ApplicationApiKeyResponse;
import com.tracelens.response.application.ApplicationHealthResponse;
import com.tracelens.response.application.ApplicationResponse;
import com.tracelens.response.application.IntegrationResponse;
import com.tracelens.security.apikey.ApiKeyAuthenticationFilter;
import com.tracelens.security.config.SecurityConfig;
import com.tracelens.security.filter.JwtAuthenticationFilter;
import com.tracelens.security.handler.RestAccessDeniedHandler;
import com.tracelens.security.handler.RestAuthenticationEntryPoint;
import com.tracelens.security.jwt.JwtTokenProvider;
import com.tracelens.security.principal.CustomUserDetailsService;
import com.tracelens.security.principal.UserPrincipal;
import com.tracelens.service.application.ApplicationApiKeyService;
import com.tracelens.service.application.ApplicationService;
import com.tracelens.service.application.IntegrationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {
        ApplicationController.class,
        ApplicationApiKeyController.class,
        ApplicationIntegrationController.class
})
@ActiveProfiles("test")
@Import({
        SecurityConfig.class,
        CorsConfig.class,
        JwtTokenProvider.class,
        JwtAuthenticationFilter.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        GlobalExceptionHandler.class,
        RequestCorrelationFilter.class
})
@EnableConfigurationProperties(AppProperties.class)
class ApplicationControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private ApplicationService applicationService;
    @MockitoBean
    private ApplicationApiKeyService apiKeyService;
    @MockitoBean
    private IntegrationService integrationService;
    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;
    @MockitoBean
    private ApiKeyAuthenticationFilter apiKeyAuthenticationFilter;

    private UserPrincipal principal(RoleName role) {
        return new UserPrincipal(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "Acme Corp",
                role.name() + " User",
                role.name().toLowerCase() + "@acme.io",
                "hash",
                role,
                AccountStatus.ACTIVE
        );
    }

    private ApplicationResponse sampleApp(UUID orgId, UUID appId) {
        return new ApplicationResponse(
                appId, orgId, "checkout-api", "Checkout", ApplicationType.BACKEND_SERVICE,
                "Spring Boot", "https://checkout.acme.io", EnvironmentType.PRODUCTION,
                ApplicationStatus.ACTIVE, ApplicationConnectionState.NOT_CONNECTED,
                1, 1, null, Instant.now(), Instant.now()
        );
    }

    @Test
    void unauthenticatedRequestsReturn401() throws Exception {
        mockMvc.perform(get(ApiConstants.APPLICATIONS_BASE_PATH))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    void adminCanRegisterApplicationGenerateKeyAndCreateIntegration() throws Exception {
        UserPrincipal admin = principal(RoleName.ADMIN);
        UUID appId = UUID.randomUUID();
        String token = jwtTokenProvider.generateAccessToken(admin);
        when(customUserDetailsService.loadUserById(admin.getUserId())).thenReturn(admin);
        when(applicationService.createApplication(any())).thenReturn(sampleApp(admin.getOrganizationId(), appId));
        when(apiKeyService.generateApiKey(eq(appId), any())).thenReturn(new ApplicationApiKeyCreatedResponse(
                UUID.randomUUID(), appId, admin.getOrganizationId(), "prod-key", "tl_live_abcdef",
                "tl_live_abcdef••••••••••••••••", "tl_live_abcdef_full_secret",
                ApiKeyStatus.ACTIVE, null, Instant.now()
        ));
        when(integrationService.createIntegration(eq(appId), any())).thenReturn(new IntegrationResponse(
                UUID.randomUUID(), appId, admin.getOrganizationId(), "OTel Collector",
                IntegrationType.OPENTELEMETRY, Map.of("endpoint", "https://otel.acme.io"),
                IntegrationStatus.CONFIGURED, null, Instant.now(), Instant.now()
        ));

        mockMvc.perform(post(ApiConstants.APPLICATIONS_BASE_PATH)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "checkout-api",
                                  "description": "Checkout",
                                  "applicationType": "BACKEND_SERVICE",
                                  "technologyStack": "Spring Boot",
                                  "applicationUrl": "https://checkout.acme.io",
                                  "environment": "PRODUCTION"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.name").value("checkout-api"));

        mockMvc.perform(post(ApiConstants.APPLICATIONS_BASE_PATH + "/" + appId + "/api-keys")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "keyName": "prod-key" }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.apiKey").value("tl_live_abcdef_full_secret"));

        mockMvc.perform(post(ApiConstants.APPLICATIONS_BASE_PATH + "/" + appId + "/integrations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "integrationName": "OTel Collector",
                                  "integrationType": "OPENTELEMETRY",
                                  "configuration": { "endpoint": "https://otel.acme.io" }
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.integrationType").value("OPENTELEMETRY"));
    }

    @Test
    void engineerCanViewApplicationsKeysAndIntegrationsButCannotMutate() throws Exception {
        UserPrincipal engineer = principal(RoleName.ENGINEER);
        UUID appId = UUID.randomUUID();
        String token = jwtTokenProvider.generateAccessToken(engineer);
        when(customUserDetailsService.loadUserById(engineer.getUserId())).thenReturn(engineer);
        when(applicationService.listApplications(any(), any(), any(), any(), any()))
                .thenReturn(new PagedResponse<>(List.of(sampleApp(engineer.getOrganizationId(), appId)), 0, 20, 1, 1, true, true));
        when(apiKeyService.listApiKeys(appId)).thenReturn(List.of(new ApplicationApiKeyResponse(
                UUID.randomUUID(), appId, engineer.getOrganizationId(), "prod-key", "tl_live_abc",
                "tl_live_abc••••••••••••••••", ApiKeyStatus.ACTIVE, null, null, null, Instant.now()
        )));
        when(integrationService.listIntegrations(eq(appId), any(), any()))
                .thenReturn(new PagedResponse<>(List.of(), 0, 20, 0, 0, true, true));

        mockMvc.perform(get(ApiConstants.APPLICATIONS_BASE_PATH)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].name").value("checkout-api"));

        mockMvc.perform(get(ApiConstants.APPLICATIONS_BASE_PATH + "/" + appId + "/api-keys")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(get(ApiConstants.APPLICATIONS_BASE_PATH + "/" + appId + "/integrations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(post(ApiConstants.APPLICATIONS_BASE_PATH)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "blocked",
                                  "applicationType": "OTHER",
                                  "technologyStack": "Go",
                                  "environment": "PRODUCTION"
                                }
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void viewerHasReadOnlyAccessToAppsHealthAndIntegrationsAndIsBlockedFromMutationsAndKeys() throws Exception {
        UserPrincipal viewer = principal(RoleName.VIEWER);
        UUID appId = UUID.randomUUID();
        String token = jwtTokenProvider.generateAccessToken(viewer);
        when(customUserDetailsService.loadUserById(viewer.getUserId())).thenReturn(viewer);
        when(applicationService.getApplicationHealth(appId)).thenReturn(new ApplicationHealthResponse(
                appId, ApplicationStatus.ACTIVE, ApplicationConnectionState.NOT_CONNECTED,
                "Awaiting ingestion", 1, 1, 0, 0, null, null, Instant.now()
        ));
        when(integrationService.listIntegrations(eq(appId), any(), any()))
                .thenReturn(new PagedResponse<>(List.of(), 0, 20, 0, 0, true, true));

        mockMvc.perform(get(ApiConstants.APPLICATIONS_BASE_PATH + "/" + appId + "/health")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.connectionStatus").value("NOT_CONNECTED"));

        mockMvc.perform(get(ApiConstants.APPLICATIONS_BASE_PATH + "/" + appId + "/integrations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(get(ApiConstants.APPLICATIONS_BASE_PATH + "/" + appId + "/api-keys")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());

        mockMvc.perform(put(ApiConstants.APPLICATIONS_BASE_PATH + "/" + appId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "updated",
                                  "applicationType": "OTHER",
                                  "technologyStack": "Go",
                                  "environment": "PRODUCTION"
                                }
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete(ApiConstants.APPLICATIONS_BASE_PATH + "/" + appId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());
    }
}
