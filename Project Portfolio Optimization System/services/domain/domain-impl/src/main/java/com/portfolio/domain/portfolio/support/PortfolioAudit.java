package com.portfolio.domain.portfolio.support;

import com.portfolio.domain.audit.entity.AuditLogEntity;
import com.portfolio.domain.audit.repository.AuditLogRepository;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PortfolioAudit {

    private final AuditLogRepository entries;

    public void success(UUID actorId, String action, String entityType, UUID entityId, Map<String, Object> payload) {
        AuditLogEntity entry = new AuditLogEntity();
        entry.setActorId(actorId);
        entry.setAction(action);
        entry.setEntityType(entityType);
        entry.setEntityId(entityId);
        entry.setOutcome("SUCCESS");
        entry.setPayload(payload == null ? new LinkedHashMap<>() : payload);
        entries.save(entry);
    }
}
