package com.portfolio.domain.reference.support;

import com.portfolio.domain.api.reference.dto.StrategicGoalResponse;
import com.portfolio.domain.reference.entity.StrategicGoalEntity;

public final class StrategicGoalResponses {

    private StrategicGoalResponses() {}

    public static StrategicGoalResponse from(StrategicGoalEntity entity) {
        return new StrategicGoalResponse(
                entity.getId(),
                entity.getCode(),
                entity.getName(),
                entity.getDescription(),
                entity.getPriority(),
                entity.isActive(),
                entity.getCreatedAt(),
                entity.getUpdatedAt(),
                entity.getVersion());
    }
}
