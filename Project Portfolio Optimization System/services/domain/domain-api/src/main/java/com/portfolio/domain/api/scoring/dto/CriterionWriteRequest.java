package com.portfolio.domain.api.scoring.dto;

import jakarta.validation.constraints.NotBlank;
import java.math.BigDecimal;

public record CriterionWriteRequest(
        @NotBlank String code,
        @NotBlank String name,
        String description,
        @NotBlank String valueType,
        String unit,
        @NotBlank String direction,
        String source,
        String normalizationMethod,
        Boolean mandatory,
        BigDecimal minAllowed,
        BigDecimal maxAllowed) {}
