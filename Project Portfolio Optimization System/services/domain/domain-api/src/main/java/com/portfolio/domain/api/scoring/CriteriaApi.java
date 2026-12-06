package com.portfolio.domain.api.scoring;

import com.portfolio.domain.api.scoring.dto.CriterionResponse;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;


@RequestMapping("/api/v1/criteria")
public interface CriteriaApi {

    @GetMapping
    List<CriterionResponse> list();
}
