package com.tracelens.response;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * Structured error payload returned inside {@link ApiResponse} on failed requests.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiError(
        String code,
        String message,
        List<FieldViolation> details
) {

    public static ApiError of(String code, String message) {
        return new ApiError(code, message, null);
    }

    public static ApiError of(String code, String message, List<FieldViolation> details) {
        return new ApiError(code, message, details == null || details.isEmpty() ? null : details);
    }

    /**
     * Individual field or parameter validation failure.
     */
    public record FieldViolation(String field, String message) {
    }
}
