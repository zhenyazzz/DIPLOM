package com.portfolio.domain.audit.web;

import com.portfolio.domain.api.audit.AuditApi;
import com.portfolio.domain.api.audit.dto.AuditEntryResponse;
import com.portfolio.domain.audit.service.AuditService;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class AuditController implements AuditApi {

    private final AuditService audit;

    @Override
    @PreAuthorize("hasAnyRole('ADMIN','DECISION_MAKER')")
    public List<AuditEntryResponse> list(UUID actor, String entityType, UUID entityId, Instant from, Instant to) {
        return audit.list(actor, entityType, entityId, from, to);
    }
}
