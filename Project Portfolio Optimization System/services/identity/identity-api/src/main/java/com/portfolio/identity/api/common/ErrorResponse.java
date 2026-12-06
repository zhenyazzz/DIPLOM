package com.portfolio.identity.api.common;

import java.util.List;


public record ErrorResponse(
        String code,
        String message,
        List<FieldError> details
) {

    public ErrorResponse(String code, String message) {
        this(code, message, List.of());
    }


    public record FieldError(String field, String message) {
    }
}
