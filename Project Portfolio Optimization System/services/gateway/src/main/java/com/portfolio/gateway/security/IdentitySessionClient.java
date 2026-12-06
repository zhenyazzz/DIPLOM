package com.portfolio.gateway.security;


public interface IdentitySessionClient {

    boolean isSessionActive(String rawAccessToken);
}
