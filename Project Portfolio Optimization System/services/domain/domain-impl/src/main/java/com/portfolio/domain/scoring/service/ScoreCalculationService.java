package com.portfolio.domain.scoring.service;

import com.portfolio.domain.api.scoring.dto.CalculateScoresRequest;
import com.portfolio.domain.api.scoring.dto.ProjectScoreResponse;
import java.util.List;

public interface ScoreCalculationService {

    List<ProjectScoreResponse> calculate(CalculateScoresRequest request);
}
