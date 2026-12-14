package com.portfolio.domain.api.portfolio.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record UpdateScenarioConstraintsRequest(
        @NotNull @DecimalMin("0") BigDecimal totalBudget,
        @Min(1) Integer maxProjects) {}
