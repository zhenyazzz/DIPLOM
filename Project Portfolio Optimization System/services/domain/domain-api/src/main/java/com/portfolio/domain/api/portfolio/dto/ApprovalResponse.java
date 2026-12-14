package com.portfolio.domain.api.portfolio.dto;

import java.time.Instant;
import java.util.UUID;

public record ApprovalResponse(
        UUID id,
        UUID scenarioId,
        UUID runId,
        String decision,
        String comment,
        UUID decidedBy,
        Instant assignedAt,
        Instant decidedAt) {}
