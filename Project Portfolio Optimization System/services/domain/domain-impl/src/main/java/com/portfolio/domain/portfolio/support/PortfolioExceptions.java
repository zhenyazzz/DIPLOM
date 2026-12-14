package com.portfolio.domain.portfolio.support;

import com.portfolio.domain.error.DomainException;
import org.springframework.http.HttpStatus;

public final class PortfolioExceptions {

    private PortfolioExceptions() {}

    public static DomainException notFound(String message) {
        return new DomainException(HttpStatus.NOT_FOUND, "NOT_FOUND", message);
    }

    public static DomainException badRequest(String code, String message) {
        return new DomainException(HttpStatus.BAD_REQUEST, code, message);
    }

    public static DomainException conflict(String code, String message) {
        return new DomainException(HttpStatus.CONFLICT, code, message);
    }

    public static DomainException badGateway(String code, String message) {
        return new DomainException(HttpStatus.BAD_GATEWAY, code, message);
    }
}
