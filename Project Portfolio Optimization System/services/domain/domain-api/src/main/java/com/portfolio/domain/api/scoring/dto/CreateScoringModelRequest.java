package com.portfolio.domain.api.scoring.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record CreateScoringModelRequest(
        @NotBlank String code,
        @NotBlank String name,
        String description,
        String method,
        String missingPolicy,
        @NotEmpty List<@Valid ModelWeightInput> weights) {}
