package com.portfolio.domain.api.project.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record ProjectCardResponse(
        UUID id,
        String code,
        String title,
        String description,
        String status,
        BigDecimal requestedBudget,
        DepartmentSummaryResponse department,
        UUID ownerId,
        List<GoalContributionResponse> goals,
        String statusReason,
        String businessCase,
        LocalDate plannedStart,
        LocalDate plannedFinish,
        String riskCategory,
        String currency) {}
