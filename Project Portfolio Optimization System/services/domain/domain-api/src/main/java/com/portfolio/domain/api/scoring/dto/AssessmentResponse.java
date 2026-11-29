package com.portfolio.domain.api.scoring.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AssessmentResponse(
        UUID id,
        UUID projectId,
        UUID modelId,
        UUID criterionId,
        UUID expertId,
        BigDecimal rawValue,
        String comment,
        String status,
        Instant submittedAt) {}
