package com.portfolio.gateway.catalog.exception;

import java.util.UUID;

public class ProjectNotFoundException extends RuntimeException {

    public ProjectNotFoundException(UUID id) {
        super("Project not found: " + id);
    }

    public ProjectNotFoundException(String message) {
        super(message);
    }
}
