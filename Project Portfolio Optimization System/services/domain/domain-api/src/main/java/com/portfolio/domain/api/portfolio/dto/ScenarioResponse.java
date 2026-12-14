package com.portfolio.domain.api.portfolio.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ScenarioResponse(
        UUID id,
        String code,
        String name,
        UUID budgetPeriodId,
        UUID scoringModelId,
        UUID financialSnapshotId,
        BigDecimal totalBudget,
        Integer maxProjects,
        String status,
        long version,
        UUID createdBy,
        Instant createdAt,
        Instant updatedAt,
        List<ScenarioItemResponse> items,
        ReadinessResponse readiness) {}
