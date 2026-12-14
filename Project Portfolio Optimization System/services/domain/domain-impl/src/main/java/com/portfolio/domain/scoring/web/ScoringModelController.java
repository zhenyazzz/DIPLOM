package com.portfolio.domain.scoring.web;

import com.portfolio.common.security.context.SecuritySupport;
import com.portfolio.domain.api.scoring.ScoringModelApi;
import com.portfolio.domain.api.scoring.dto.CreateScoringModelRequest;
import com.portfolio.domain.api.scoring.dto.ScoringModelResponse;
import com.portfolio.domain.scoring.service.ScoringCommandService;
import com.portfolio.domain.scoring.service.ScoringQueryService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ScoringModelController implements ScoringModelApi {

    private final ScoringQueryService scoring;
    private final ScoringCommandService commands;
    private final SecuritySupport security;

    @Override
    public List<ScoringModelResponse> list() {
        return scoring.listModels();
    }

    @Override
    public ScoringModelResponse get(UUID id) {
        return scoring.getModel(id);
    }

    @Override
    @PreAuthorize("hasAnyRole('EXPERT_ANALYST','DECISION_MAKER','ADMIN')")
    public ScoringModelResponse create(CreateScoringModelRequest request) {
        return commands.createModel(request, security.requireUserId());
    }

    @Override
    @PreAuthorize("hasAnyRole('EXPERT_ANALYST','DECISION_MAKER','ADMIN')")
    public ScoringModelResponse activate(UUID id) {
        return commands.activateModel(id, security.requireUserId());
    }
}
