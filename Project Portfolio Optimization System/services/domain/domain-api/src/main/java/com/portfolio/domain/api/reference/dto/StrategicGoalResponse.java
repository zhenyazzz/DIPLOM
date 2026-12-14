package com.portfolio.domain.api.reference.dto;

import java.time.Instant;
import java.util.UUID;

public record StrategicGoalResponse(
        UUID id,
        String code,
        String name,
        String description,
        int priority,
        boolean active,
        Instant createdAt,
        Instant updatedAt,
        Long version) {}
