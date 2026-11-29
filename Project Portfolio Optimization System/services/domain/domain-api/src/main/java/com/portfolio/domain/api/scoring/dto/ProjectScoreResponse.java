package com.portfolio.domain.api.scoring.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record ProjectScoreResponse(
        UUID id,
        UUID projectId,
        UUID modelId,
        BigDecimal totalScore,
        Map<String, CriterionContributionResponse> criterionContributions,
        String inputFingerprint,
        Instant calculatedAt,
        boolean current) {}
