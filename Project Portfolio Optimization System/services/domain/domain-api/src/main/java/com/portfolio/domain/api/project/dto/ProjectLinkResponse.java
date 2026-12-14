package com.portfolio.domain.api.project.dto;

import java.time.Instant;
import java.util.UUID;

public record ProjectLinkResponse(
        UUID id,
        UUID fromProjectId,
        UUID toProjectId,
        String linkType,
        Instant createdAt) {}
