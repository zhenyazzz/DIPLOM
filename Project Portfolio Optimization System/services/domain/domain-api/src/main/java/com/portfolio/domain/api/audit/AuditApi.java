package com.portfolio.domain.api.audit;

import com.portfolio.domain.api.audit.dto.AuditEntryResponse;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

@RequestMapping("/api/v1/audit")
public interface AuditApi {

    @GetMapping
    List<AuditEntryResponse> list(
            @RequestParam(name = "actor", required = false) UUID actor,
            @RequestParam(name = "entityType", required = false) String entityType,
            @RequestParam(name = "entityId", required = false) UUID entityId,
            @RequestParam(name = "from", required = false) Instant from,
            @RequestParam(name = "to", required = false) Instant to);
}
