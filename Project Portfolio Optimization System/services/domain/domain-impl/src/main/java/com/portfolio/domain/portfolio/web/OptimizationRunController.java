package com.portfolio.domain.portfolio.web;

import com.portfolio.common.security.context.SecuritySupport;
import com.portfolio.domain.api.portfolio.OptimizationRunApi;
import com.portfolio.domain.api.portfolio.dto.OptimizationRunResponse;
import com.portfolio.domain.api.portfolio.dto.RunAcceptedResponse;
import com.portfolio.domain.portfolio.service.OptimizationService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class OptimizationRunController implements OptimizationRunApi {

    private final OptimizationService runs;
    private final SecuritySupport security;

    @Override
    @PreAuthorize("hasAnyRole('INITIATOR','EXPERT_ANALYST','DECISION_MAKER','ADMIN')")
    public List<OptimizationRunResponse> listByScenario(UUID id) {
        return runs.listByScenario(id);
    }

    @Override
    @PreAuthorize("hasAnyRole('EXPERT_ANALYST','DECISION_MAKER','ADMIN')")
    public RunAcceptedResponse start(UUID id) {
        return runs.enqueue(id, security.requireUserId());
    }

    @Override
    @PreAuthorize("hasAnyRole('INITIATOR','EXPERT_ANALYST','DECISION_MAKER','ADMIN')")
    public OptimizationRunResponse get(UUID id) {
        return runs.get(id);
    }
}
