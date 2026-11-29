package com.portfolio.finance.messaging;

import java.time.Instant;
import java.util.UUID;

public record FinancialSnapshotPublished(
        UUID id, UUID fileId, String sha256, UUID publishedBy, Instant publishedAt, String label) {}
