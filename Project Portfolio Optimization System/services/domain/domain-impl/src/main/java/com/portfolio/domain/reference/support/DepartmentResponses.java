package com.portfolio.domain.reference.support;

import com.portfolio.domain.api.reference.dto.DepartmentResponse;
import com.portfolio.domain.reference.entity.DepartmentEntity;

public final class DepartmentResponses {

    private DepartmentResponses() {}

    public static DepartmentResponse from(DepartmentEntity entity) {
        return new DepartmentResponse(
                entity.getId(),
                entity.getCode(),
                entity.getName(),
                entity.getParentId(),
                entity.isActive(),
                entity.getCreatedAt(),
                entity.getUpdatedAt(),
                entity.getVersion());
    }
}
