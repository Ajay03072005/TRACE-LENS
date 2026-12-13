package com.tracelens.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.tracelens.commons.constants.ApiConstants;
import org.slf4j.MDC;

import java.time.Instant;

/**
 * Standard envelope for all TraceLens REST API responses.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(
        boolean success,
        String message,
        T data,
        ApiError error,
        Instant timestamp,
        String path,
        String requestId
) {

    public static <T> ApiResponse<T> ok(T data) {
        return ok(null, data);
    }

    public static <T> ApiResponse<T> ok(String message, T data) {
        return new ApiResponse<>(
                true,
                message,
                data,
                null,
                Instant.now(),
                null,
                MDC.get(ApiConstants.MDC_REQUEST_ID)
        );
    }

    public static ApiResponse<Void> error(ApiError error, String path) {
        return new ApiResponse<>(
                false,
                error.message(),
                null,
                error,
                Instant.now(),
                path,
                MDC.get(ApiConstants.MDC_REQUEST_ID)
        );
    }
}
