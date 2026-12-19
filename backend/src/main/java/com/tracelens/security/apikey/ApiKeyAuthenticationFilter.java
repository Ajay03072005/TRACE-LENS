package com.tracelens.security.apikey;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tracelens.commons.constants.ApiConstants;
import com.tracelens.commons.exception.BaseException;
import com.tracelens.commons.exception.ErrorCode;
import com.tracelens.commons.exception.ForbiddenException;
import com.tracelens.commons.exception.UnauthorizedException;
import com.tracelens.response.ApiError;
import com.tracelens.response.ApiResponse;
import com.tracelens.service.application.ApiKeyAuthenticationService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Authenticates external telemetry ingestion requests exclusively via application API keys
 * ({@code X-TraceLens-Key} or {@code Authorization: ApiKey ...}); user JWT Bearer tokens are ignored.
 */
@Component
public class ApiKeyAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(ApiKeyAuthenticationFilter.class);
    private static final String API_KEY_AUTH_SCHEME = "ApiKey ";

    private final ApiKeyAuthenticationService apiKeyAuthenticationService;
    private final ObjectMapper objectMapper;

    public ApiKeyAuthenticationFilter(
            ApiKeyAuthenticationService apiKeyAuthenticationService,
            ObjectMapper objectMapper
    ) {
        this.apiKeyAuthenticationService = apiKeyAuthenticationService;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return uri == null || !uri.startsWith(ApiConstants.INGEST_BASE_PATH);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String rawApiKey = extractApiKey(request);
        if (rawApiKey == null || rawApiKey.isBlank()) {
            filterChain.doFilter(request, response);
            return;
        }

        try {
            ApplicationApiKeyContext context = apiKeyAuthenticationService.authenticate(rawApiKey);
            SecurityContextHolder.getContext().setAuthentication(new ApiKeyAuthenticationToken(context));
            filterChain.doFilter(request, response);
        } catch (UnauthorizedException | ForbiddenException ex) {
            SecurityContextHolder.clearContext();
            log.debug("Rejected ingestion API key on {}: {}", request.getRequestURI(), ex.getMessage());
            writeError(response, request, ex);
        }
    }

    private String extractApiKey(HttpServletRequest request) {
        String headerKey = request.getHeader(ApiConstants.API_KEY_HEADER);
        if (headerKey != null && !headerKey.isBlank()) {
            return headerKey.trim();
        }
        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authHeader != null && authHeader.startsWith(API_KEY_AUTH_SCHEME)) {
            return authHeader.substring(API_KEY_AUTH_SCHEME.length()).trim();
        }
        return null;
    }

    private void writeError(
            HttpServletResponse response,
            HttpServletRequest request,
            BaseException ex
    ) throws IOException {
        ErrorCode code = ex.getErrorCode();
        response.setStatus(code.getStatus().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        ApiError error = ApiError.of(code.getCode(), ex.getMessage());
        objectMapper.writeValue(response.getOutputStream(), ApiResponse.error(error, request.getRequestURI()));
    }
}
