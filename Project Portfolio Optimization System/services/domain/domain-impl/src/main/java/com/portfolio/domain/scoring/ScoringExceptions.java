package com.portfolio.domain.scoring;

import com.portfolio.domain.error.DomainException;
import org.springframework.http.HttpStatus;

final class ScoringExceptions {

    private ScoringExceptions() {}

    static DomainException notFound(String message) {
        return new DomainException(HttpStatus.NOT_FOUND, "NOT_FOUND", message);
    }

    static DomainException badRequest(String code, String message) {
        return new DomainException(HttpStatus.BAD_REQUEST, code, message);
    }

    static DomainException conflict(String code, String message) {
        return new DomainException(HttpStatus.CONFLICT, code, message);
    }

    static DomainException badGateway(String code, String message) {
        return new DomainException(HttpStatus.BAD_GATEWAY, code, message);
    }
}
