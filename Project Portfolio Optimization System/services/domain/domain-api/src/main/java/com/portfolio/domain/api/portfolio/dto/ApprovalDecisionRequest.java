package com.portfolio.domain.api.portfolio.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record ApprovalDecisionRequest(
        @NotNull UUID runId,
        @NotBlank String decision,
        @NotBlank String comment) {}
