package com.portfolio.domain.api.audit.dto;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record AuditEntryResponse(
        UUID id,
        Instant occurredAt,
        UUID actorId,
        String action,
        String entityType,
        UUID entityId,
        String requestId,
        String outcome,
        Map<String, Object> payload) {}
