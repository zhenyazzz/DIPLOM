package com.portfolio.domain.api.portfolio;

import com.portfolio.domain.api.portfolio.dto.PortfolioReportResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;

@RequestMapping("/api/v1")
public interface PortfolioReportApi {

    @GetMapping("/reports")
    List<PortfolioReportResponse> list(
            @RequestParam(required = false) UUID scenarioId,
            @RequestParam(required = false) UUID runId);

    @GetMapping("/reports/{id}")
    PortfolioReportResponse get(@PathVariable UUID id);

    @PostMapping("/runs/{id}/reports")
    @ResponseStatus(HttpStatus.CREATED)
    PortfolioReportResponse generate(@PathVariable UUID id);
}
