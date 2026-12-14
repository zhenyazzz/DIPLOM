package com.portfolio.domain.scoring.service;

import com.portfolio.domain.api.scoring.dto.CreateScoringModelRequest;
import com.portfolio.domain.api.scoring.dto.CriterionResponse;
import com.portfolio.domain.api.scoring.dto.CriterionWriteRequest;
import com.portfolio.domain.api.scoring.dto.ScoringModelResponse;
import java.util.UUID;

public interface ScoringCommandService {

    CriterionResponse createCriterion(CriterionWriteRequest request);

    CriterionResponse updateCriterion(UUID id, CriterionWriteRequest request);

    CriterionResponse deactivateCriterion(UUID id);

    ScoringModelResponse createModel(CreateScoringModelRequest request, UUID actorId);

    ScoringModelResponse activateModel(UUID id, UUID actorId);
}
