package com.tracelens.controller.ingestion;

import com.tracelens.commons.config.AppProperties;
import com.tracelens.commons.config.CorsConfig;
import com.tracelens.commons.constants.ApiConstants;
import com.tracelens.commons.exception.ErrorCode;
import com.tracelens.commons.exception.ForbiddenException;
import com.tracelens.commons.exception.GlobalExceptionHandler;
import com.tracelens.commons.exception.UnauthorizedException;
import com.tracelens.commons.util.RequestCorrelationFilter;
import com.tracelens.controller.user.UserController;
import com.tracelens.entity.application.EnvironmentType;
import com.tracelens.entity.auth.RoleName;
import com.tracelens.entity.user.AccountStatus;
import com.tracelens.response.ingestion.TelemetryIngestionResponse;
import com.tracelens.security.apikey.ApiKeyAuthenticationFilter;
import com.tracelens.security.apikey.ApplicationApiKeyContext;
import com.tracelens.security.config.SecurityConfig;
import com.tracelens.security.filter.JwtAuthenticationFilter;
import com.tracelens.security.handler.RestAccessDeniedHandler;
import com.tracelens.security.handler.RestAuthenticationEntryPoint;
import com.tracelens.security.jwt.JwtTokenProvider;
import com.tracelens.security.principal.CustomUserDetailsService;
import com.tracelens.security.principal.UserPrincipal;
import com.tracelens.service.application.ApiKeyAuthenticationService;
import com.tracelens.service.ingestion.LogIngestionService;
import com.tracelens.service.ingestion.MetricIngestionService;
import com.tracelens.service.ingestion.TraceIngestionService;
import com.tracelens.service.user.UserService;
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

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {TelemetryIngestionController.class, UserController.class})
@ActiveProfiles("test")
@Import({
        SecurityConfig.class,
        CorsConfig.class,
        JwtTokenProvider.class,
        JwtAuthenticationFilter.class,
        ApiKeyAuthenticationFilter.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        GlobalExceptionHandler.class,
        RequestCorrelationFilter.class
})
@EnableConfigurationProperties(AppProperties.class)
class TelemetryIngestionControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private LogIngestionService logIngestionService;
    @MockitoBean
    private MetricIngestionService metricIngestionService;
    @MockitoBean
    private TraceIngestionService traceIngestionService;
    @MockitoBean
    private ApiKeyAuthenticationService apiKeyAuthenticationService;
    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;
    @MockitoBean
    private UserService userService;

    private ApplicationApiKeyContext sampleKeyContext() {
        return new ApplicationApiKeyContext(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                "checkout-api",
                EnvironmentType.PRODUCTION,
                "tl_live_abcdef"
        );
    }

    @Test
    void rejectsMissingApiKeyWith401() throws Exception {
        mockMvc.perform(post(ApiConstants.INGEST_BASE_PATH + "/logs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    void rejectsUserJwtTokenOnIngestionEndpointWithoutApiKey() throws Exception {
        UserPrincipal user = new UserPrincipal(
                UUID.randomUUID(), UUID.randomUUID(), "Acme", "Admin",
                "admin@acme.io", "hash", RoleName.ADMIN, AccountStatus.ACTIVE);
        String jwt = jwtTokenProvider.generateAccessToken(user);
        when(customUserDetailsService.loadUserById(user.getUserId())).thenReturn(user);

        mockMvc.perform(post(ApiConstants.INGEST_BASE_PATH + "/logs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    void rejectsApiKeyOnUserManagementEndpoints() throws Exception {
        when(apiKeyAuthenticationService.authenticate("tl_live_valid_key")).thenReturn(sampleKeyContext());

        mockMvc.perform(get(ApiConstants.USERS_BASE_PATH + "/me")
                        .header(ApiConstants.API_KEY_HEADER, "tl_live_valid_key"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    void rejectsInvalidRevokedAndExpiredApiKeys() throws Exception {
        when(apiKeyAuthenticationService.authenticate("tl_live_bad"))
                .thenThrow(new UnauthorizedException(ErrorCode.INVALID_TOKEN, "Invalid application API key"));
        when(apiKeyAuthenticationService.authenticate("tl_live_revoked"))
                .thenThrow(new UnauthorizedException(ErrorCode.INVALID_TOKEN, "Application API key has been revoked"));
        when(apiKeyAuthenticationService.authenticate("tl_live_expired"))
                .thenThrow(new UnauthorizedException(ErrorCode.INVALID_TOKEN, "Application API key has expired"));

        for (String key : List.of("tl_live_bad", "tl_live_revoked", "tl_live_expired")) {
            mockMvc.perform(post(ApiConstants.INGEST_BASE_PATH + "/metrics")
                            .header(ApiConstants.API_KEY_HEADER, key)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.error.code").value("INVALID_TOKEN"));
        }
    }

    @Test
    void rejectsInactiveApplicationWith403() throws Exception {
        when(apiKeyAuthenticationService.authenticate("tl_live_inactive"))
                .thenThrow(new ForbiddenException("Target application is not active"));

        mockMvc.perform(post(ApiConstants.INGEST_BASE_PATH + "/traces")
                        .header(ApiConstants.API_KEY_HEADER, "tl_live_inactive")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    @Test
    void acceptsValidApiKeyForAllThreeIngestionEndpoints() throws Exception {
        when(apiKeyAuthenticationService.authenticate("tl_live_valid")).thenReturn(sampleKeyContext());
        when(logIngestionService.ingestLogs(any())).thenReturn(TelemetryIngestionResponse.of(1, 1, 0, List.of()));
        when(metricIngestionService.ingestMetrics(any())).thenReturn(TelemetryIngestionResponse.of(1, 1, 0, List.of()));
        when(traceIngestionService.ingestTraces(any())).thenReturn(TelemetryIngestionResponse.of(1, 1, 0, List.of()));

        mockMvc.perform(post(ApiConstants.INGEST_BASE_PATH + "/logs")
                        .header(ApiConstants.API_KEY_HEADER, "tl_live_valid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accepted").value(1));

        mockMvc.perform(post(ApiConstants.INGEST_BASE_PATH + "/metrics")
                        .header(ApiConstants.API_KEY_HEADER, "tl_live_valid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accepted").value(1));

        mockMvc.perform(post(ApiConstants.INGEST_BASE_PATH + "/traces")
                        .header(ApiConstants.API_KEY_HEADER, "tl_live_valid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accepted").value(1));
    }
}
