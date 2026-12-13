package com.tracelens.request.auth;

import com.tracelens.commons.validation.StrongPassword;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResetPasswordRequest(
        @NotBlank(message = "Reset token is required")
        @Size(max = 256, message = "Reset token is invalid")
        String token,

        @NotBlank(message = "New password is required")
        @StrongPassword
        String newPassword
) {
}
