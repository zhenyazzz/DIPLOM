package com.portfolio.domain.audit.support;

import com.portfolio.domain.api.audit.dto.AuditEntryResponse;
import com.portfolio.domain.audit.entity.AuditLogEntity;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public final class AuditMappings {

    private AuditMappings() {}

    public static AuditEntryResponse toResponse(AuditLogEntity entity, Map<String, Object> payload) {
        Map<String, Object> safePayload = payload == null || payload.isEmpty()
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(payload));
        return new AuditEntryResponse(
                entity.getId(),
                entity.getOccurredAt(),
                entity.getActorId(),
                entity.getAction(),
                entity.getEntityType(),
                entity.getEntityId(),
                entity.getRequestId(),
                entity.getOutcome(),
                safePayload);
    }
}
