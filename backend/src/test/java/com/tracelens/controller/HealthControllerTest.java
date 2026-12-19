package com.tracelens.controller;

import com.tracelens.commons.config.AppProperties;
import com.tracelens.commons.config.CorsConfig;
import com.tracelens.commons.constants.ApiConstants;
import com.tracelens.commons.exception.GlobalExceptionHandler;
import com.tracelens.commons.util.RequestCorrelationFilter;
import com.tracelens.response.HealthResponse;
import com.tracelens.response.HealthResponse.DependencyStatus;
import com.tracelens.security.apikey.ApiKeyAuthenticationFilter;
import com.tracelens.security.config.SecurityConfig;
import com.tracelens.security.filter.JwtAuthenticationFilter;
import com.tracelens.security.handler.RestAccessDeniedHandler;
import com.tracelens.security.handler.RestAuthenticationEntryPoint;
import com.tracelens.security.jwt.JwtTokenProvider;
import com.tracelens.security.principal.CustomUserDetailsService;
import com.tracelens.service.HealthService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.Map;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = HealthController.class)
@org.springframework.test.context.ActiveProfiles("test")
@Import({
                SecurityConfig.class,
                CorsConfig.class,
                JwtAuthenticationFilter.class,
                RestAuthenticationEntryPoint.class,
                RestAccessDeniedHandler.class,
                GlobalExceptionHandler.class,
                RequestCorrelationFilter.class
})
@EnableConfigurationProperties(AppProperties.class)
class HealthControllerTest {

        @Autowired
        private MockMvc mockMvc;

        @MockitoBean
        private HealthService healthService;
        @MockitoBean
        private JwtTokenProvider jwtTokenProvider;
        @MockitoBean
        private CustomUserDetailsService customUserDetailsService;
    @MockitoBean
    private ApiKeyAuthenticationFilter apiKeyAuthenticationFilter;

        @Test
        void healthReturnsOkWhenDependenciesAreUp() throws Exception {
                HealthResponse payload = new HealthResponse(
                                "UP",
                                "tracelens-backend",
                                Instant.now(),
                                Map.of("database", new DependencyStatus("UP", "PostgreSQL")));
                when(healthService.checkHealth()).thenReturn(payload);

                mockMvc.perform(get(ApiConstants.HEALTH_PATH).header(ApiConstants.REQUEST_ID_HEADER, "req-health-01"))
                                .andExpect(status().isOk())
                                .andExpect(header().string(ApiConstants.REQUEST_ID_HEADER, "req-health-01"))
                                .andExpect(jsonPath("$.success").value(true))
                                .andExpect(jsonPath("$.data.status").value("UP"))
                                .andExpect(jsonPath("$.data.dependencies.database.status").value("UP"))
                                .andExpect(jsonPath("$.requestId").value("req-health-01"));
        }

        @Test
        void healthReturnsServiceUnavailableWhenDatabaseIsDown() throws Exception {
                HealthResponse payload = new HealthResponse(
                                "DOWN",
                                "tracelens-backend",
                                Instant.now(),
                                Map.of("database", new DependencyStatus("DOWN", "Database unreachable")));
                when(healthService.checkHealth()).thenReturn(payload);

                mockMvc.perform(get(ApiConstants.HEALTH_PATH))
                                .andExpect(status().isServiceUnavailable())
                                .andExpect(header().exists(ApiConstants.REQUEST_ID_HEADER))
                                .andExpect(jsonPath("$.success").value(true))
                                .andExpect(jsonPath("$.data.status").value("DOWN"))
                                .andExpect(jsonPath("$.data.dependencies.database.status").value("DOWN"));
        }

        @Test
        void protectedUnknownEndpointRequiresAuthentication() throws Exception {
                mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/unknown-route"))
                                .andExpect(status().isUnauthorized())
                                .andExpect(jsonPath("$.success").value(false))
                                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"))
                                .andExpect(jsonPath("$.path").value(ApiConstants.API_V1_PREFIX + "/unknown-route"));
        }

        @Test
        void corsPreflightAllowsConfiguredFrontendOrigin() throws Exception {
                mockMvc.perform(options(ApiConstants.HEALTH_PATH)
                                .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                                .andExpect(status().isOk())
                                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN,
                                                "http://localhost:5173"));
        }
}
