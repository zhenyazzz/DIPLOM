package com.portfolio.domain.reference.support;

import com.portfolio.domain.error.DomainException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

public final class ReferenceConflicts {

    private ReferenceConflicts() {}

    public static DomainException duplicateCode(String message) {
        return new DomainException(HttpStatus.CONFLICT, "DUPLICATE_CODE", message);
    }

    public static DomainException inUse(String message) {
        return new DomainException(HttpStatus.CONFLICT, "REFERENCE_IN_USE", message);
    }

    public static DomainException notFound(String message) {
        return new DomainException(HttpStatus.NOT_FOUND, "NOT_FOUND", message);
    }

    public static DomainException badRequest(String code, String message) {
        return new DomainException(HttpStatus.BAD_REQUEST, code, message);
    }

    public static boolean uniqueViolation(DataIntegrityViolationException ex) {
        Throwable cause = ex.getMostSpecificCause();
        String text = cause.getMessage();
        if (text == null) {
            return false;
        }
        String lower = text.toLowerCase();
        return lower.contains("duplicate") || lower.contains("unique");
    }
}
