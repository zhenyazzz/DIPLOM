package com.portfolio.domain.api.scoring.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ScoringModelResponse(
        UUID id,
        String code,
        String name,
        String description,
        int versionNo,
        String status,
        String method,
        String missingPolicy,
        UUID createdBy,
        Instant activatedAt,
        List<ModelWeightResponse> weights) {}
