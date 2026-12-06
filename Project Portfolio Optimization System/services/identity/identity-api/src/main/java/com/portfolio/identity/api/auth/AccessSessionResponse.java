package com.portfolio.identity.api.auth;

import java.util.UUID;


public record AccessSessionResponse(String jti, UUID userId, String role) {
}
