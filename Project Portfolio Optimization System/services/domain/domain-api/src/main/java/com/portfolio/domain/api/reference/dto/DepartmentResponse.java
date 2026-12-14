package com.portfolio.domain.api.reference.dto;

import java.time.Instant;
import java.util.UUID;

public record DepartmentResponse(
        UUID id,
        String code,
        String name,
        UUID parentId,
        boolean active,
        Instant createdAt,
        Instant updatedAt,
        Long version) {}
