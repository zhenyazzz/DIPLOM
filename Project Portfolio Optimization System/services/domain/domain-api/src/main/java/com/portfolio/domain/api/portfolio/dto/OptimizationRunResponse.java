package com.portfolio.domain.api.portfolio.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OptimizationRunResponse(
        UUID id,
        UUID scenarioId,
        long scenarioVersion,
        String status,
        String algorithmCode,
        String algorithmVersion,
        BigDecimal objectiveValue,
        BigDecimal budgetUsed,
        String inputSha256,
        String errorCode,
        String errorMessage,
        Instant queuedAt,
        Instant startedAt,
        Instant finishedAt,
        List<RunItemResponse> items) {}
