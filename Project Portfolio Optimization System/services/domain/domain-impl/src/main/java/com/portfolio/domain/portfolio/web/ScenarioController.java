package com.portfolio.domain.portfolio.web;

import com.portfolio.common.security.context.SecuritySupport;
import com.portfolio.domain.api.portfolio.ScenarioApi;
import com.portfolio.domain.api.portfolio.dto.AddScenarioItemRequest;
import com.portfolio.domain.api.portfolio.dto.CreateScenarioRequest;
import com.portfolio.domain.api.portfolio.dto.ReadinessResponse;
import com.portfolio.domain.api.portfolio.dto.ScenarioResponse;
import com.portfolio.domain.api.portfolio.dto.UpdateScenarioConstraintsRequest;
import com.portfolio.domain.api.portfolio.dto.UpdateScenarioItemRequest;
import com.portfolio.domain.portfolio.service.ScenarioService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ScenarioController implements ScenarioApi {

    private final ScenarioService scenarios;
    private final SecuritySupport security;

    @Override
    @PreAuthorize("hasAnyRole('INITIATOR','EXPERT_ANALYST','DECISION_MAKER','ADMIN')")
    public com.portfolio.domain.api.portfolio.dto.ScenarioListResponse list(
            String status, String q, Integer page, Integer size) {
        return scenarios.list(status, q, page, size);
    }

    @Override
    @PreAuthorize("hasAnyRole('EXPERT_ANALYST','ADMIN')")
    public ScenarioResponse create(CreateScenarioRequest request) {
        return scenarios.create(request, security.requireUserId());
    }

    @Override
    @PreAuthorize("hasAnyRole('INITIATOR','EXPERT_ANALYST','DECISION_MAKER','ADMIN')")
    public ScenarioResponse get(UUID id) {
        return scenarios.get(id);
    }

    @Override
    @PreAuthorize("hasAnyRole('EXPERT_ANALYST','ADMIN')")
    public ScenarioResponse updateConstraints(UUID id, UpdateScenarioConstraintsRequest request) {
        return scenarios.updateConstraints(id, request, security.requireUserId());
    }

    @Override
    @PreAuthorize("hasAnyRole('EXPERT_ANALYST','ADMIN')")
    public ScenarioResponse addItem(UUID id, AddScenarioItemRequest request) {
        return scenarios.addItem(id, request, security.requireUserId());
    }

    @Override
    @PreAuthorize("hasAnyRole('EXPERT_ANALYST','ADMIN')")
    public ScenarioResponse updateItem(UUID id, UUID projectId, UpdateScenarioItemRequest request) {
        return scenarios.updateItem(id, projectId, request, security.requireUserId());
    }

    @Override
    @PreAuthorize("hasAnyRole('EXPERT_ANALYST','ADMIN')")
    public void removeItem(UUID id, UUID projectId) {
        scenarios.removeItem(id, projectId, security.requireUserId());
    }

    @Override
    @PreAuthorize("hasAnyRole('INITIATOR','EXPERT_ANALYST','DECISION_MAKER','ADMIN')")
    public ReadinessResponse readiness(UUID id) {
        return scenarios.readiness(id);
    }
}
