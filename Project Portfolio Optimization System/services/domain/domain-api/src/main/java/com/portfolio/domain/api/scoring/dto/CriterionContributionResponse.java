package com.portfolio.domain.api.scoring.dto;

import java.math.BigDecimal;

public record CriterionContributionResponse(
        BigDecimal raw, BigDecimal normalized, BigDecimal weight, BigDecimal contribution) {}
