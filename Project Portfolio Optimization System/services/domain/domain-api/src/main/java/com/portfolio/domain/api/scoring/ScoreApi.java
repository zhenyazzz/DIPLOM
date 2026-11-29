package com.portfolio.domain.api.scoring;

import com.portfolio.domain.api.scoring.dto.CalculateScoresRequest;
import com.portfolio.domain.api.scoring.dto.ProjectScoreResponse;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * SAW scores ({@code /api/v1/scores}). Calculation persists current rows; listing is a read.
 */
@RequestMapping("/api/v1/scores")
public interface ScoreApi {

    @GetMapping
    List<ProjectScoreResponse> list(
            @RequestParam(name = "projectId", required = false) UUID projectId,
            @RequestParam(name = "modelId", required = false) UUID modelId,
            @RequestParam(name = "currentOnly", required = false, defaultValue = "false") boolean currentOnly);

    @PostMapping("/calculate")
    List<ProjectScoreResponse> calculate(@Valid @RequestBody CalculateScoresRequest request);
}
