package com.portfolio.identity.api.identity;

import jakarta.validation.constraints.NotNull;


public record ChangeRoleRequest(
        @NotNull
        UserRole role
) {
}
