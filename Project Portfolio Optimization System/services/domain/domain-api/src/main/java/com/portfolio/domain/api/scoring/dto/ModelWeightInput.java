package com.portfolio.domain.api.scoring.dto;

import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

public record ModelWeightInput(
        @NotNull UUID criterionId,
        @NotNull BigDecimal weight,
        String direction,
        Boolean mandatory,
        Integer sortOrder,
        BigDecimal fixedMin,
        BigDecimal fixedMax) {}
