package com.portfolio.domain.reference.support;

public final class ReferenceTexts {

    private ReferenceTexts() {}

    public static String required(String raw, int max, String field) {
        String trimmed = raw == null ? "" : raw.trim();
        if (trimmed.isEmpty() || trimmed.length() > max) {
            throw ReferenceConflicts.badRequest("INVALID_REFERENCE", field + " is invalid");
        }
        return trimmed;
    }

    public static String optional(String raw, int max, String field) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > max) {
            throw ReferenceConflicts.badRequest("INVALID_REFERENCE", field + " is invalid");
        }
        return trimmed;
    }
}
