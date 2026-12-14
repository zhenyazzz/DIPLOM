package com.portfolio.domain.api.scoring.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record ModelWeightResponse(
        UUID criterionId,
        String criterionCode,
        String criterionName,
        String direction,
        boolean mandatory,
        BigDecimal weight,
        int sortOrder,
        BigDecimal fixedMin,
        BigDecimal fixedMax) {}
