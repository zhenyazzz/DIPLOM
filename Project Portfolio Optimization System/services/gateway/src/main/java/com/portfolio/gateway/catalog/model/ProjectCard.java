package com.portfolio.gateway.catalog.model;

import java.util.List;
import java.util.UUID;

public record ProjectCard(
        UUID id,
        String code,
        String title,
        String description,
        ProjectStatus status,
        String requestedBudget,
        DepartmentCard department,
        List<GoalContributionCard> goals,
        ParticipantCard initiator,
        String statusReason,
        String businessCase,
        String plannedStart,
        String plannedFinish,
        String riskCategory,
        String currency) {}
