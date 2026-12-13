package com.tracelens.response.auth;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.tracelens.response.user.UserResponse;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record AuthResponse(
        String accessToken,
        String refreshToken,
        String tokenType,
        long expiresInSeconds,
        UserResponse user,
        OrganizationSummaryResponse organization
) {
}
