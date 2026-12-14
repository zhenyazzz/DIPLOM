package com.portfolio.domain.portfolio.service;

import com.portfolio.domain.api.portfolio.dto.OptimizationRunResponse;
import com.portfolio.domain.api.portfolio.dto.RunAcceptedResponse;
import java.util.List;
import java.util.UUID;

public interface OptimizationService {

    RunAcceptedResponse enqueue(UUID scenarioId, UUID actorId);

    OptimizationRunResponse get(UUID id);

    List<OptimizationRunResponse> listByScenario(UUID scenarioId);

    void execute(UUID runId);
}
