package com.portfolio.identity.api.identity;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Admin create-user payload.
 */
public record CreateUserRequest(
        @Email
        @NotBlank
        String email,

        @NotBlank
        @Size(min = 1, max = 120)
        String displayName,

        @NotBlank
        @Size(min = 8, max = 128)
        String password,

        @NotNull
        UserRole role
) {
}
