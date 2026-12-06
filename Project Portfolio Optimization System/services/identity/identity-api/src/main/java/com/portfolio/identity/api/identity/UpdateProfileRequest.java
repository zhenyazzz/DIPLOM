package com.portfolio.identity.api.identity;

import jakarta.validation.constraints.Size;


public record UpdateProfileRequest(
        @Size(min = 1, max = 120)
        String displayName,

        String currentPassword,

        @Size(min = 8, max = 128)
        String newPassword
) {
}
