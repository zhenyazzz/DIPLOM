package com.portfolio.domain.scoring.web;

import com.portfolio.domain.api.scoring.ScoreApi;
import com.portfolio.domain.api.scoring.dto.CalculateScoresRequest;
import com.portfolio.domain.api.scoring.dto.ProjectScoreResponse;
import com.portfolio.domain.scoring.service.ScoreCalculationService;
import com.portfolio.domain.scoring.service.ScoringQueryService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ScoreController implements ScoreApi {

    private final ScoringQueryService scoring;
    private final ScoreCalculationService calculation;

    @Override
    public List<ProjectScoreResponse> list(UUID projectId, UUID modelId, boolean currentOnly) {
        return scoring.listScores(projectId, modelId, currentOnly);
    }

    @Override
    public List<ProjectScoreResponse> calculate(CalculateScoresRequest request) {
        return calculation.calculate(request);
    }
}
