package com.tracelens.controller.user;

import com.tracelens.commons.config.AppProperties;
import com.tracelens.commons.config.CorsConfig;
import com.tracelens.commons.constants.ApiConstants;
import com.tracelens.commons.exception.ForbiddenException;
import com.tracelens.commons.exception.GlobalExceptionHandler;
import com.tracelens.commons.util.RequestCorrelationFilter;
import com.tracelens.entity.auth.RoleName;
import com.tracelens.entity.user.AccountStatus;
import com.tracelens.response.PagedResponse;
import com.tracelens.response.user.UserResponse;
import com.tracelens.security.apikey.ApiKeyAuthenticationFilter;
import com.tracelens.security.config.SecurityConfig;
import com.tracelens.security.filter.JwtAuthenticationFilter;
import com.tracelens.security.handler.RestAccessDeniedHandler;
import com.tracelens.security.handler.RestAuthenticationEntryPoint;
import com.tracelens.security.jwt.JwtTokenProvider;
import com.tracelens.security.principal.CustomUserDetailsService;
import com.tracelens.security.principal.UserPrincipal;
import com.tracelens.service.user.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = UserController.class)
@org.springframework.test.context.ActiveProfiles("test")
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
class UserControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private UserService userService;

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

    private UserResponse toResponse(UserPrincipal p) {
        return new UserResponse(
                p.getUserId(),
                p.getFullName(),
                p.getEmail(),
                p.getRole(),
                p.getAccountStatus(),
                p.getOrganizationId(),
                p.getOrganizationName(),
                Instant.now(),
                Instant.now()
        );
    }

    @Test
    void unauthenticatedRequestReturns401() throws Exception {
        mockMvc.perform(get(ApiConstants.USERS_BASE_PATH + "/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    void tamperedJwtTokenReturns401() throws Exception {
        UserPrincipal admin = principal(RoleName.ADMIN);
        String token = jwtTokenProvider.generateAccessToken(admin);
        String tampered = token.substring(0, token.length() - 3) + "xyz";

        mockMvc.perform(get(ApiConstants.USERS_BASE_PATH + "/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tampered))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    void adminCanListOrganizationUsers() throws Exception {
        UserPrincipal admin = principal(RoleName.ADMIN);
        String token = jwtTokenProvider.generateAccessToken(admin);
        when(customUserDetailsService.loadUserById(admin.getUserId())).thenReturn(admin);
        when(userService.listOrganizationUsers(null, null))
                .thenReturn(new PagedResponse<>(List.of(toResponse(admin)), 0, 20, 1, 1, true, true));

        mockMvc.perform(get(ApiConstants.USERS_BASE_PATH)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.content[0].email").value(admin.getEmail()));
    }

    @Test
    void engineerAndViewerCannotAccessAdminUserManagement() throws Exception {
        for (RoleName role : List.of(RoleName.ENGINEER, RoleName.VIEWER)) {
            UserPrincipal user = principal(role);
            String token = jwtTokenProvider.generateAccessToken(user);
            when(customUserDetailsService.loadUserById(user.getUserId())).thenReturn(user);

            mockMvc.perform(get(ApiConstants.USERS_BASE_PATH)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));

            mockMvc.perform(put(ApiConstants.USERS_BASE_PATH + "/" + UUID.randomUUID() + "/role")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    { "role": "ADMIN" }
                                    """))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void engineerAndViewerCanReadOwnProfile() throws Exception {
        UserPrincipal viewer = principal(RoleName.VIEWER);
        String token = jwtTokenProvider.generateAccessToken(viewer);
        when(customUserDetailsService.loadUserById(viewer.getUserId())).thenReturn(viewer);
        when(userService.getCurrentUser()).thenReturn(toResponse(viewer));

        mockMvc.perform(get(ApiConstants.USERS_BASE_PATH + "/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("VIEWER"));
    }

    @Test
    void crossOrganizationLookupReturns403() throws Exception {
        UserPrincipal admin = principal(RoleName.ADMIN);
        UUID otherOrgUserId = UUID.randomUUID();
        String token = jwtTokenProvider.generateAccessToken(admin);
        when(customUserDetailsService.loadUserById(admin.getUserId())).thenReturn(admin);
        when(userService.getOrganizationUser(otherOrgUserId))
                .thenThrow(new ForbiddenException("Cross-organization access denied"));

        mockMvc.perform(get(ApiConstants.USERS_BASE_PATH + "/" + otherOrgUserId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }
}
