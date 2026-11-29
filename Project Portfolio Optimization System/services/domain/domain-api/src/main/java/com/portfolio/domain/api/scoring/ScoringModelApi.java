package com.portfolio.domain.api.scoring;

import com.portfolio.domain.api.scoring.dto.ScoringModelResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * Read contract for scoring models and their weights ({@code /api/v1/scoring-models}).
 */
@RequestMapping("/api/v1/scoring-models")
public interface ScoringModelApi {

    @GetMapping
    List<ScoringModelResponse> list();

    @GetMapping("/{id}")
    ScoringModelResponse get(@PathVariable UUID id);
}
