package com.portfolio.domain.scoring.service;

import com.portfolio.domain.api.scoring.dto.CriterionResponse;
import com.portfolio.domain.api.scoring.dto.ProjectScoreResponse;
import com.portfolio.domain.api.scoring.dto.ScoringModelResponse;
import java.util.List;
import java.util.UUID;

public interface ScoringQueryService {

    List<CriterionResponse> listCriteria();

    CriterionResponse getCriterion(UUID id);

    List<ScoringModelResponse> listModels();

    ScoringModelResponse getModel(UUID id);

    List<ProjectScoreResponse> listScores(UUID projectId, UUID modelId, boolean currentOnly);
}
