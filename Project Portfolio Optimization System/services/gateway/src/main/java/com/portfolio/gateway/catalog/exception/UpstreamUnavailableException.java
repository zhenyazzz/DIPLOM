package com.portfolio.gateway.catalog.exception;

public class UpstreamUnavailableException extends RuntimeException {

    private final String code;

    public UpstreamUnavailableException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
