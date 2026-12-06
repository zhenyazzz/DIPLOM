package com.portfolio.identity.api.identity;

import java.util.UUID;


public record UserResponse(
        UUID id,
        String email,
        String displayName,
        UserRole role,
        boolean blocked
) {
}
