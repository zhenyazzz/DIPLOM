package com.portfolio.domain.api.portfolio.dto;

import java.math.BigDecimal;

public record DepartmentPortfolioSlice(
        String departmentCode,
        String departmentName,
        int projectCount,
        BigDecimal budgetUsed) {}
