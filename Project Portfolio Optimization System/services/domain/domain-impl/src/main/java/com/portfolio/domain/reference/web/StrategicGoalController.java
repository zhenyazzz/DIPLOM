package com.portfolio.domain.reference.web;

import com.portfolio.domain.api.reference.StrategicGoalApi;
import com.portfolio.domain.api.reference.dto.StrategicGoalCreateRequest;
import com.portfolio.domain.api.reference.dto.StrategicGoalResponse;
import com.portfolio.domain.api.reference.dto.StrategicGoalUpdateRequest;
import com.portfolio.domain.reference.service.StrategicGoalService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class StrategicGoalController implements StrategicGoalApi {

    private final StrategicGoalService goals;

    @Override
    @PreAuthorize("hasAnyRole('INITIATOR','EXPERT_ANALYST','DECISION_MAKER','ADMIN')")
    public List<StrategicGoalResponse> list(Boolean active) {
        return goals.list(active);
    }

    @Override
    @PreAuthorize("hasAnyRole('INITIATOR','EXPERT_ANALYST','DECISION_MAKER','ADMIN')")
    public StrategicGoalResponse get(UUID id) {
        return goals.get(id);
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    public StrategicGoalResponse create(StrategicGoalCreateRequest request) {
        return goals.create(request);
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    public StrategicGoalResponse update(UUID id, StrategicGoalUpdateRequest request) {
        return goals.update(id, request);
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    public StrategicGoalResponse deactivate(UUID id) {
        return goals.deactivate(id);
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    public void delete(UUID id) {
        goals.delete(id);
    }
}
