package com.portfolio.domain.reference.service;

import com.portfolio.domain.api.reference.dto.StrategicGoalCreateRequest;
import com.portfolio.domain.api.reference.dto.StrategicGoalResponse;
import com.portfolio.domain.api.reference.dto.StrategicGoalUpdateRequest;
import java.util.List;
import java.util.UUID;

public interface StrategicGoalService {

    List<StrategicGoalResponse> list(Boolean active);

    StrategicGoalResponse get(UUID id);

    StrategicGoalResponse create(StrategicGoalCreateRequest request);

    StrategicGoalResponse update(UUID id, StrategicGoalUpdateRequest request);

    StrategicGoalResponse deactivate(UUID id);

    void delete(UUID id);
}
