package com.portfolio.domain.api.portfolio;

import com.portfolio.domain.api.portfolio.dto.OptimizationRunResponse;
import com.portfolio.domain.api.portfolio.dto.RunAcceptedResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;

@RequestMapping("/api/v1")
public interface OptimizationRunApi {

    @GetMapping("/scenarios/{id}/runs")
    List<OptimizationRunResponse> listByScenario(@PathVariable UUID id);

    @PostMapping("/scenarios/{id}/runs")
    @ResponseStatus(HttpStatus.ACCEPTED)
    RunAcceptedResponse start(@PathVariable UUID id);

    @GetMapping("/runs/{id}")
    OptimizationRunResponse get(@PathVariable UUID id);
}
