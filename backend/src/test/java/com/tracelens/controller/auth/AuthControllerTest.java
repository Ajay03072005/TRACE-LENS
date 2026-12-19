package com.tracelens.controller.auth;

import com.tracelens.commons.config.AppProperties;
import com.tracelens.commons.config.CorsConfig;
import com.tracelens.commons.constants.ApiConstants;
import com.tracelens.commons.exception.ConflictException;
import com.tracelens.commons.exception.GlobalExceptionHandler;
import com.tracelens.commons.util.RequestCorrelationFilter;
import com.tracelens.entity.auth.RoleName;
import com.tracelens.entity.user.AccountStatus;
import com.tracelens.response.auth.AuthResponse;
import com.tracelens.response.auth.OrganizationSummaryResponse;
import com.tracelens.response.user.UserResponse;
import com.tracelens.security.apikey.ApiKeyAuthenticationFilter;
import com.tracelens.security.config.SecurityConfig;
import com.tracelens.security.filter.JwtAuthenticationFilter;
import com.tracelens.security.handler.RestAccessDeniedHandler;
import com.tracelens.security.handler.RestAuthenticationEntryPoint;
import com.tracelens.security.jwt.JwtTokenProvider;
import com.tracelens.security.principal.CustomUserDetailsService;
import com.tracelens.service.auth.AuthService;
import com.tracelens.service.auth.PasswordResetService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = AuthController.class)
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
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;
    @MockitoBean
    private PasswordResetService passwordResetService;
    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;
    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;
    @MockitoBean
    private ApiKeyAuthenticationFilter apiKeyAuthenticationFilter;

    private AuthService.AuthResult sampleAuthResult(boolean includeRefreshInBody) {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UserResponse user = new UserResponse(
                userId,
                "Jane Doe",
                "jane@acme.io",
                RoleName.ADMIN,
                AccountStatus.ACTIVE,
                orgId,
                "Acme Corp",
                Instant.now(),
                Instant.now()
        );
        AuthResponse response = new AuthResponse(
                "jwt-access-token",
                includeRefreshInBody ? "raw-refresh-token" : null,
                "Bearer",
                900L,
                user,
                new OrganizationSummaryResponse(orgId, "Acme Corp")
        );
        return new AuthService.AuthResult(response, "raw-refresh-token", 604800L);
    }

    @Test
    void registerReturns201AndSetsHttpOnlyRefreshCookie() throws Exception {
        when(authService.register(any(), eq(false))).thenReturn(sampleAuthResult(false));

        mockMvc.perform(post(ApiConstants.AUTH_BASE_PATH + "/register")
                        .header(ApiConstants.AUTH_TRANSPORT_HEADER, ApiConstants.COOKIE_TRANSPORT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Jane Doe",
                                  "email": "jane@acme.io",
                                  "password": "StrongPassword1!",
                                  "organizationName": "Acme Corp"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("HttpOnly")))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accessToken").value("jwt-access-token"))
                .andExpect(jsonPath("$.data.refreshToken").doesNotExist())
                .andExpect(jsonPath("$.data.user.role").value("ADMIN"));
    }

    @Test
    void registerRejectsWeakPasswordInvalidEmailAndMissingFields() throws Exception {
        mockMvc.perform(post(ApiConstants.AUTH_BASE_PATH + "/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "",
                                  "email": "not-an-email",
                                  "password": "weak",
                                  "organizationName": ""
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details").isArray());
    }

    @Test
    void registerReturns409OnDuplicateEmail() throws Exception {
        when(authService.register(any(), anyBoolean()))
                .thenThrow(new ConflictException("An account with this email already exists"));

        mockMvc.perform(post(ApiConstants.AUTH_BASE_PATH + "/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Jane Doe",
                                  "email": "jane@acme.io",
                                  "password": "StrongPassword1!",
                                  "organizationName": "Acme Corp"
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("CONFLICT"));
    }

    @Test
    void loginReturnsGenericErrorOnInvalidCredentials() throws Exception {
        when(authService.login(any(), any(), anyBoolean()))
                .thenThrow(new BadCredentialsException("Bad credentials"));

        mockMvc.perform(post(ApiConstants.AUTH_BASE_PATH + "/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "jane@acme.io",
                                  "password": "WrongPassword1!"
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVALID_CREDENTIALS"))
                .andExpect(jsonPath("$.error.message").value("Invalid email or password"));
    }

    @Test
    void loginReturns403ForDisabledAccount() throws Exception {
        when(authService.login(any(), any(), anyBoolean()))
                .thenThrow(new DisabledException("Account is disabled"));

        mockMvc.perform(post(ApiConstants.AUTH_BASE_PATH + "/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "disabled@acme.io",
                                  "password": "StrongPassword1!"
                                }
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("ACCOUNT_DISABLED"));
    }

    @Test
    void refreshReadsHttpOnlyCookieAndRotatesSession() throws Exception {
        when(authService.refresh("cookie-refresh-token", false)).thenReturn(sampleAuthResult(false));

        mockMvc.perform(post(ApiConstants.AUTH_BASE_PATH + "/refresh")
                        .header(ApiConstants.AUTH_TRANSPORT_HEADER, ApiConstants.COOKIE_TRANSPORT)
                        .cookie(new Cookie("tracelens_refresh_token", "cookie-refresh-token")))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("tracelens_refresh_token=raw-refresh-token")))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accessToken").value("jwt-access-token"));
    }

    @Test
    void logoutRevokesCookieSessionAndClearsCookie() throws Exception {
        mockMvc.perform(post(ApiConstants.AUTH_BASE_PATH + "/logout")
                        .cookie(new Cookie("tracelens_refresh_token", "cookie-refresh-token")))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")))
                .andExpect(jsonPath("$.success").value(true));

        verify(authService).logout("cookie-refresh-token");
    }

    @Test
    void forgotPasswordReturnsGenericMessage() throws Exception {
        mockMvc.perform(post(ApiConstants.AUTH_BASE_PATH + "/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "email": "nobody@acme.io" }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(passwordResetService).requestReset(any());
    }
}
