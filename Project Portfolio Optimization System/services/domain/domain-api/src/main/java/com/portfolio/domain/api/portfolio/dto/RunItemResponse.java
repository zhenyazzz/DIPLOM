package com.portfolio.domain.api.portfolio.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record RunItemResponse(
        UUID projectId,
        boolean selected,
        BigDecimal score,
        BigDecimal cost,
        String selectionReason) {}
