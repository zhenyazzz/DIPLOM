package com.portfolio.finance.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record SnapshotResponse(
        UUID id,
        UUID sourceSessionId,
        UUID fileId,
        String sha256,
        UUID publishedBy,
        Instant publishedAt,
        BigDecimal discountRate,
        String label,
        BigDecimal npv,
        List<ProjectCashFlowResponse> projects) {}
