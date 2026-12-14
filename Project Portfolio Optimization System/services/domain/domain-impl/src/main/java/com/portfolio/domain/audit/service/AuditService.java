package com.portfolio.domain.audit.service;

import com.portfolio.domain.api.audit.dto.AuditEntryResponse;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface AuditService {

    void record(UUID actorId, String action, String entityType, UUID entityId, String outcome, String detailJson);

    List<AuditEntryResponse> list(UUID actorId, String entityType, UUID entityId, Instant from, Instant to);
}
