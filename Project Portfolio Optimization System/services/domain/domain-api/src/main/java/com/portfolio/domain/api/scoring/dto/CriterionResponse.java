package com.portfolio.domain.api.scoring.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record CriterionResponse(
        UUID id,
        String code,
        String name,
        String description,
        String valueType,
        String unit,
        String direction,
        String source,
        String normalizationMethod,
        boolean mandatory,
        BigDecimal minAllowed,
        BigDecimal maxAllowed,
        boolean active) {}
