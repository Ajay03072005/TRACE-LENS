package com.tracelens.security.handler;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tracelens.commons.exception.ErrorCode;
import com.tracelens.response.ApiError;
import com.tracelens.response.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Returns standardized JSON 403 responses when an authenticated user lacks required permissions.
 */
@Component
public class RestAccessDeniedHandler implements AccessDeniedHandler {

    private final ObjectMapper objectMapper;

    public RestAccessDeniedHandler(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void handle(
            HttpServletRequest request,
            HttpServletResponse response,
            AccessDeniedException accessDeniedException
    ) throws IOException {
        response.setStatus(ErrorCode.FORBIDDEN.getStatus().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        ApiError error = ApiError.of(ErrorCode.FORBIDDEN.getCode(), "Access denied");
        objectMapper.writeValue(response.getOutputStream(), ApiResponse.error(error, request.getRequestURI()));
    }
}
