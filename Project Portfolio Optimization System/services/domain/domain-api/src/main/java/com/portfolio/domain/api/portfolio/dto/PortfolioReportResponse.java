package com.portfolio.domain.api.portfolio.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record PortfolioReportResponse(
        UUID id,
        UUID runId,
        UUID scenarioId,
        String reportType,
        UUID fileId,
        String sha256,
        UUID generatedBy,
        Instant generatedAt,
        BigDecimal totalBudget,
        BigDecimal budgetUsed,
        BigDecimal objectiveValue,
        List<ReportLineResponse> composition,
        List<ReportLineResponse> excluded,
        List<DepartmentPortfolioSlice> byDepartment) {}
