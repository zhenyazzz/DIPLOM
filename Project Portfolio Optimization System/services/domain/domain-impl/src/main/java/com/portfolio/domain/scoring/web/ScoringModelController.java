package com.portfolio.domain.scoring.web;

import com.portfolio.domain.api.scoring.ScoringModelApi;
import com.portfolio.domain.api.scoring.dto.ScoringModelResponse;
import com.portfolio.domain.scoring.service.ScoringQueryService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ScoringModelController implements ScoringModelApi {

    private final ScoringQueryService scoring;

    @Override
    public List<ScoringModelResponse> list() {
        return scoring.listModels();
    }

    @Override
    public ScoringModelResponse get(UUID id) {
        return scoring.getModel(id);
    }
}
