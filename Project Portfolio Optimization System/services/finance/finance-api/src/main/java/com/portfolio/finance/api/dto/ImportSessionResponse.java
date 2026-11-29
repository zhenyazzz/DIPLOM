package com.portfolio.finance.api.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ImportSessionResponse(
        UUID id,
        UUID fileId,
        String sha256,
        String status,
        UUID uploadedBy,
        UUID budgetPeriodId,
        Integer rowCount,
        Integer errorCount,
        UUID publishedSnapshotId,
        Instant createdAt,
        Instant updatedAt,
        List<ImportErrorResponse> errors) {}
