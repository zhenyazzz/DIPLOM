package com.portfolio.domain.portfolio.service;

import com.portfolio.domain.api.portfolio.dto.AddScenarioItemRequest;
import com.portfolio.domain.api.portfolio.dto.CreateScenarioRequest;
import com.portfolio.domain.api.portfolio.dto.ReadinessResponse;
import com.portfolio.domain.api.portfolio.dto.ScenarioListResponse;
import com.portfolio.domain.api.portfolio.dto.ScenarioResponse;
import com.portfolio.domain.api.portfolio.dto.UpdateScenarioConstraintsRequest;
import com.portfolio.domain.api.portfolio.dto.UpdateScenarioItemRequest;
import java.util.UUID;

public interface ScenarioService {

    ScenarioResponse create(CreateScenarioRequest request, UUID actorId);

    ScenarioListResponse list(String status, String q, Integer page, Integer size);

    ScenarioResponse get(UUID id);

    ScenarioResponse updateConstraints(UUID id, UpdateScenarioConstraintsRequest request, UUID actorId);

    ScenarioResponse addItem(UUID id, AddScenarioItemRequest request, UUID actorId);

    ScenarioResponse updateItem(UUID id, UUID projectId, UpdateScenarioItemRequest request, UUID actorId);

    void removeItem(UUID id, UUID projectId, UUID actorId);

    ReadinessResponse readiness(UUID id);
}
