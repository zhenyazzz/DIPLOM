package com.portfolio.identity.api.auth;


public record TokenResponse(
        String accessToken,
        String tokenType,
        long expiresIn
) {

    public TokenResponse(String accessToken, long expiresIn) {
        this(accessToken, "Bearer", expiresIn);
    }
}
