package com.portfolio.domain.api.reference.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record BudgetPeriodResponse(
        UUID id,
        String code,
        String name,
        LocalDate startsOn,
        LocalDate endsOn,
        String status,
        Instant createdAt,
        Instant updatedAt) {}
