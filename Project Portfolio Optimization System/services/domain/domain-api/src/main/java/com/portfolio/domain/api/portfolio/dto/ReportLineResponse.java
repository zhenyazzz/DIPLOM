package com.portfolio.domain.api.portfolio.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record ReportLineResponse(
        UUID projectId,
        String projectCode,
        String title,
        String departmentCode,
        String selectionFlag,
        boolean selected,
        BigDecimal score,
        BigDecimal cost,
        String selectionReason) {}
