package com.portfolio.domain.portfolio.service;

import com.portfolio.domain.api.portfolio.dto.PortfolioReportResponse;
import java.util.List;
import java.util.UUID;

public interface ReportService {

    List<PortfolioReportResponse> list(UUID scenarioId, UUID runId);

    PortfolioReportResponse get(UUID id);

    PortfolioReportResponse generate(UUID runId, UUID actorId);
}
