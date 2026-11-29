package com.portfolio.domain.scoring.web;

import com.portfolio.domain.api.scoring.CriteriaApi;
import com.portfolio.domain.api.scoring.dto.CriterionResponse;
import com.portfolio.domain.scoring.service.ScoringQueryService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class CriteriaController implements CriteriaApi {

    private final ScoringQueryService scoring;

    @Override
    public List<CriterionResponse> list() {
        return scoring.listCriteria();
    }
}
