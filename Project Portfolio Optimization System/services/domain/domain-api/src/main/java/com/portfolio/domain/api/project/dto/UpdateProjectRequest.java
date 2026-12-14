package com.portfolio.domain.api.project.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record UpdateProjectRequest(
        @NotBlank String title,
        String description,
        String businessCase,
        @NotNull UUID departmentId,
        @NotNull @DecimalMin("0") BigDecimal requestedBudget,
        @NotEmpty List<@Valid GoalContributionInput> goals,
        LocalDate plannedStart,
        LocalDate plannedFinish,
        String riskCategory,
        String currency,
        String status) {}
