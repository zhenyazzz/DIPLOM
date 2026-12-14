package com.portfolio.domain.portfolio.web;

import com.portfolio.common.security.context.SecuritySupport;
import com.portfolio.domain.api.portfolio.PortfolioReportApi;
import com.portfolio.domain.api.portfolio.dto.PortfolioReportResponse;
import com.portfolio.domain.portfolio.service.ReportService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class PortfolioReportController implements PortfolioReportApi {

    private final ReportService reports;
    private final SecuritySupport security;

    @Override
    @PreAuthorize("hasAnyRole('INITIATOR','EXPERT_ANALYST','DECISION_MAKER','ADMIN')")
    public List<PortfolioReportResponse> list(UUID scenarioId, UUID runId) {
        return reports.list(scenarioId, runId);
    }

    @Override
    @PreAuthorize("hasAnyRole('INITIATOR','EXPERT_ANALYST','DECISION_MAKER','ADMIN')")
    public PortfolioReportResponse get(UUID id) {
        return reports.get(id);
    }

    @Override
    @PreAuthorize("hasAnyRole('EXPERT_ANALYST','DECISION_MAKER','ADMIN')")
    public PortfolioReportResponse generate(UUID id) {
        return reports.generate(id, security.requireUserId());
    }
}
