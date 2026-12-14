package com.portfolio.domain.api.portfolio.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record AddScenarioItemRequest(
        @NotNull UUID projectId,
        String selectionFlag,
        Boolean mandatory,
        Boolean forbidden) {}
