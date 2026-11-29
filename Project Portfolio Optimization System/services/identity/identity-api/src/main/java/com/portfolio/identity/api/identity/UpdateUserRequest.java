package com.portfolio.identity.api.identity;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

/**
 * Admin update-user payload. Null fields are left unchanged; blank password is ignored.
 */
public record UpdateUserRequest(
        @Email
        String email,

        @Size(min = 1, max = 120)
        String displayName,

        @Size(min = 8, max = 128)
        String password,

        UserRole role
) {
}
