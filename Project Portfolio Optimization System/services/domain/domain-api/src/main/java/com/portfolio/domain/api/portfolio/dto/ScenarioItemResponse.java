package com.portfolio.domain.api.portfolio.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record ScenarioItemResponse(
        UUID projectId,
        String projectCode,
        String projectTitle,
        String selectionFlag,
        BigDecimal requestedBudget) {}
