package com.portfolio.domain.api.scoring.dto;

import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

public record UpsertAssessmentRequest(
        @NotNull UUID projectId,
        @NotNull UUID modelId,
        @NotNull UUID criterionId,
        @NotNull BigDecimal rawValue,
        String comment) {}
