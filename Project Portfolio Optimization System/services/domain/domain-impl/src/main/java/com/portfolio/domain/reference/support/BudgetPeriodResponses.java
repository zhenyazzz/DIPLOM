package com.portfolio.domain.reference.support;

import com.portfolio.domain.api.reference.dto.BudgetPeriodResponse;
import com.portfolio.domain.reference.entity.BudgetPeriodEntity;

public final class BudgetPeriodResponses {

    private BudgetPeriodResponses() {}

    public static BudgetPeriodResponse from(BudgetPeriodEntity entity) {
        return new BudgetPeriodResponse(
                entity.getId(),
                entity.getCode(),
                entity.getName(),
                entity.getStartsOn(),
                entity.getEndsOn(),
                entity.getStatus(),
                entity.getCreatedAt(),
                entity.getUpdatedAt());
    }
}
