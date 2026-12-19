package com.tracelens.request.application;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public record CreateApiKeyRequest(
        @NotBlank(message = "Key name is required")
        @Size(min = 2, max = 120, message = "Key name must be between 2 and 120 characters")
        String keyName,

        @Future(message = "Expiration timestamp must be in the future")
        Instant expiresAt
) {
}
