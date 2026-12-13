package com.tracelens.security.handler;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tracelens.commons.exception.ErrorCode;
import com.tracelens.response.ApiError;
import com.tracelens.response.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Returns standardized JSON 401 responses when an unauthenticated request targets a protected endpoint.
 */
@Component
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ObjectMapper objectMapper;

    public RestAuthenticationEntryPoint(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void commence(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException authException
    ) throws IOException {
        response.setStatus(ErrorCode.UNAUTHORIZED.getStatus().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        ApiError error = ApiError.of(ErrorCode.UNAUTHORIZED.getCode(), "Authentication required");
        objectMapper.writeValue(response.getOutputStream(), ApiResponse.error(error, request.getRequestURI()));
    }
}
