package com.portfolio.domain.api.portfolio.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

public record CreateScenarioRequest(
        @NotBlank @Size(max = 60) String code,
        @NotBlank @Size(max = 200) String name,
        @NotNull UUID budgetPeriodId,
        @NotNull UUID scoringModelId,
        @NotNull @DecimalMin("0") BigDecimal totalBudget,
        @Min(1) Integer maxProjects,
        UUID financialSnapshotId) {}
