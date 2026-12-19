package com.tracelens.controller.processing;

import com.tracelens.commons.config.AppProperties;
import com.tracelens.commons.config.CorsConfig;
import com.tracelens.commons.constants.ApiConstants;
import com.tracelens.commons.exception.GlobalExceptionHandler;
import com.tracelens.commons.exception.ResourceNotFoundException;
import com.tracelens.commons.util.RequestCorrelationFilter;
import com.tracelens.entity.auth.RoleName;
import com.tracelens.entity.processing.ProcessingStatus;
import com.tracelens.entity.processing.TelemetryType;
import com.tracelens.entity.user.AccountStatus;
import com.tracelens.response.PagedResponse;
import com.tracelens.response.processing.ProcessingErrorResponse;
import com.tracelens.response.processing.ProcessingRecordResponse;
import com.tracelens.response.processing.ProcessingSummaryResponse;
import com.tracelens.security.apikey.ApiKeyAuthenticationFilter;
import com.tracelens.security.config.SecurityConfig;
import com.tracelens.security.filter.JwtAuthenticationFilter;
import com.tracelens.security.handler.RestAccessDeniedHandler;
import com.tracelens.security.handler.RestAuthenticationEntryPoint;
import com.tracelens.security.jwt.JwtTokenProvider;
import com.tracelens.security.principal.CustomUserDetailsService;
import com.tracelens.security.principal.UserPrincipal;
import com.tracelens.service.processing.ProcessingQueryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = TelemetryProcessingController.class)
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
class TelemetryProcessingControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private ProcessingQueryService processingQueryService;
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

    @Test
    void rejectsUnauthenticatedRequestsToProcessingMonitoringEndpoints() throws Exception {
        mockMvc.perform(get(ApiConstants.PROCESSING_BASE_PATH + "/summary"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void allowsViewerEngineerAndAdminToInspectSummaryRecordsAndErrors() throws Exception {
        UserPrincipal viewer = principal(RoleName.VIEWER);
        String token = jwtTokenProvider.generateAccessToken(viewer);
        when(customUserDetailsService.loadUserById(viewer.getUserId())).thenReturn(viewer);

        ProcessingSummaryResponse summary = new ProcessingSummaryResponse(
                viewer.getOrganizationId(),
                null,
                5L,
                Map.of(ProcessingStatus.PROCESSED, 4L, ProcessingStatus.SKIPPED, 1L),
                Map.of(TelemetryType.LOG, 5L),
                12.0
        );
        when(processingQueryService.getSummary(null)).thenReturn(summary);

        mockMvc.perform(get(ApiConstants.PROCESSING_BASE_PATH + "/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totalRecords").value(5));

        ProcessingErrorResponse errorRow = new ProcessingErrorResponse(
                UUID.randomUUID(), viewer.getOrganizationId(), UUID.randomUUID(),
                TelemetryType.LOG, UUID.randomUUID(), ProcessingStatus.REJECTED,
                "Log message must not be blank", 0, Instant.now(), Instant.now(), Instant.now()
        );
        when(processingQueryService.getErrors(eq(null), eq(null), eq(null), any()))
                .thenReturn(new PagedResponse<>(List.of(errorRow), 0, 20, 1, 1, true, true));

        mockMvc.perform(get(ApiConstants.PROCESSING_BASE_PATH + "/errors")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].status").value("REJECTED"));

        ProcessingRecordResponse recRow = new ProcessingRecordResponse(
                UUID.randomUUID(), viewer.getOrganizationId(), UUID.randomUUID(),
                TelemetryType.METRIC, UUID.randomUUID(), "hash", ProcessingStatus.PROCESSED,
                null, 0, Instant.now(), Instant.now(), 4L, Instant.now(), Instant.now()
        );
        when(processingQueryService.getRecords(eq(null), eq(TelemetryType.METRIC), eq(null), any()))
                .thenReturn(new PagedResponse<>(List.of(recRow), 0, 20, 1, 1, true, true));

        mockMvc.perform(get(ApiConstants.PROCESSING_BASE_PATH + "/records")
                        .param("telemetryType", "METRIC")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].telemetryType").value("METRIC"));
    }

    @Test
    void returnsNotFoundForForeignOrganizationProcessingRecord() throws Exception {
        UserPrincipal engineer = principal(RoleName.ENGINEER);
        String token = jwtTokenProvider.generateAccessToken(engineer);
        when(customUserDetailsService.loadUserById(engineer.getUserId())).thenReturn(engineer);

        UUID foreignId = UUID.randomUUID();
        when(processingQueryService.getProcessingStatus(foreignId))
                .thenThrow(new ResourceNotFoundException("Processing record", foreignId));

        mockMvc.perform(get(ApiConstants.PROCESSING_BASE_PATH + "/status/" + foreignId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void rejectsApiKeyOnlyRequestsOnProcessingMonitoringEndpoints() throws Exception {
        mockMvc.perform(get(ApiConstants.PROCESSING_BASE_PATH + "/summary")
                        .header(ApiConstants.API_KEY_HEADER, "tl_live_sample_secret_value"))
                .andExpect(status().isUnauthorized());
    }
}
