package com.portfolio.domain.api.scoring.dto;

import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

public record CalculateScoresRequest(@NotNull UUID modelId, List<UUID> projectIds) {}
