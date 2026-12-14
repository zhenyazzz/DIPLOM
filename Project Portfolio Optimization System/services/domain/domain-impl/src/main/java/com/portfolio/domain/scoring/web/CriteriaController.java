package com.portfolio.domain.scoring.web;

import com.portfolio.domain.api.scoring.CriteriaApi;
import com.portfolio.domain.api.scoring.dto.CriterionResponse;
import com.portfolio.domain.api.scoring.dto.CriterionWriteRequest;
import com.portfolio.domain.scoring.service.ScoringCommandService;
import com.portfolio.domain.scoring.service.ScoringQueryService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class CriteriaController implements CriteriaApi {

    private final ScoringQueryService scoring;
    private final ScoringCommandService commands;

    @Override
    public List<CriterionResponse> list() {
        return scoring.listCriteria();
    }

    @Override
    @PreAuthorize("hasAnyRole('EXPERT_ANALYST','DECISION_MAKER','ADMIN')")
    public CriterionResponse create(CriterionWriteRequest request) {
        return commands.createCriterion(request);
    }

    @Override
    @PreAuthorize("hasAnyRole('EXPERT_ANALYST','DECISION_MAKER','ADMIN')")
    public CriterionResponse update(UUID id, CriterionWriteRequest request) {
        return commands.updateCriterion(id, request);
    }

    @Override
    @PreAuthorize("hasAnyRole('EXPERT_ANALYST','DECISION_MAKER','ADMIN')")
    public CriterionResponse deactivate(UUID id) {
        return commands.deactivateCriterion(id);
    }
}
