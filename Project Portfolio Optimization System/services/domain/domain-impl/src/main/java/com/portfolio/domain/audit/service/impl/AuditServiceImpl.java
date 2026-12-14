package com.portfolio.domain.audit.service.impl;

import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;
import com.portfolio.domain.api.audit.dto.AuditEntryResponse;
import com.portfolio.domain.audit.entity.AuditLogEntity;
import com.portfolio.domain.audit.repository.AuditLogRepository;
import com.portfolio.domain.audit.service.AuditService;
import com.portfolio.domain.audit.support.AuditMappings;
import com.portfolio.domain.audit.support.AuditOutcomes;
import com.portfolio.domain.audit.support.AuditPayloadSanitizer;
import com.portfolio.domain.error.DomainException;
import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Service
@RequiredArgsConstructor
@Transactional
public class AuditServiceImpl implements AuditService {

    private static final int ACTION_MAX = 100;
    private static final int ENTITY_TYPE_MAX = 80;
    private static final int REQUEST_ID_MAX = 100;
    private static final TypeReference<LinkedHashMap<String, Object>> PAYLOAD_TYPE = new TypeReference<>() {};

    private final AuditLogRepository auditLog;
    private final JsonMapper jsonMapper;

    @Override
    public void record(UUID actorId, String action, String entityType, UUID entityId, String outcome, String detailJson) {
        String storedAction = requireCode(action, ACTION_MAX, "INVALID_AUDIT_ACTION", "Audit action is required");
        String storedEntityType =
                requireCode(entityType, ENTITY_TYPE_MAX, "INVALID_AUDIT_ENTITY", "Audit entity type is required");
        String storedOutcome = requireOutcome(outcome);
        Map<String, Object> payload = sanitize(detailJson);

        AuditLogEntity entry = new AuditLogEntity();
        entry.setOccurredAt(Instant.now());
        entry.setActorId(actorId);
        entry.setAction(storedAction);
        entry.setEntityType(storedEntityType);
        entry.setEntityId(entityId);
        entry.setRequestId(currentRequestId());
        entry.setOutcome(storedOutcome);
        entry.setPayload(payload);
        auditLog.save(entry);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AuditEntryResponse> list(UUID actorId, String entityType, UUID entityId, Instant from, Instant to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "INVALID_RANGE", "from must be before or equal to to");
        }
        String storedEntityType = blankToNull(entityType);
        Specification<AuditLogEntity> specification = (root, query, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (actorId != null) {
                predicates.add(builder.equal(root.get("actorId"), actorId));
            }
            if (storedEntityType != null) {
                predicates.add(builder.equal(root.get("entityType"), storedEntityType));
            }
            if (entityId != null) {
                predicates.add(builder.equal(root.get("entityId"), entityId));
            }
            if (from != null) {
                predicates.add(builder.greaterThanOrEqualTo(root.get("occurredAt"), from));
            }
            if (to != null) {
                predicates.add(builder.lessThanOrEqualTo(root.get("occurredAt"), to));
            }
            if (predicates.isEmpty()) {
                return builder.conjunction();
            }
            return builder.and(predicates.toArray(new Predicate[0]));
        };
        return auditLog.findAll(specification, Sort.by(Sort.Direction.DESC, "occurredAt")).stream()
                .map(entry -> AuditMappings.toResponse(entry, entry.getPayload()))
                .toList();
    }

    private Map<String, Object> sanitize(String detailJson) {
        ObjectNode objectNode;
        if (detailJson == null || detailJson.isBlank()) {
            objectNode = JsonNodeFactory.instance.objectNode();
        } else {
            JsonNode parsed;
            try {
                parsed = jsonMapper.readTree(detailJson);
            } catch (JacksonException ex) {
                throw new DomainException(
                        HttpStatus.BAD_REQUEST, "INVALID_AUDIT_PAYLOAD", "Audit detail must be a JSON object");
            }
            if (!parsed.isObject()) {
                throw new DomainException(
                        HttpStatus.BAD_REQUEST, "INVALID_AUDIT_PAYLOAD", "Audit detail must be a JSON object");
            }
            objectNode = (ObjectNode) parsed;
        }
        ObjectNode limited = AuditPayloadSanitizer.limitSize(AuditPayloadSanitizer.sanitize(objectNode));
        Map<String, Object> payload = jsonMapper.convertValue(limited, PAYLOAD_TYPE);
        if (payload == null) {
            return new LinkedHashMap<>();
        }
        return payload;
    }

    private static String requireOutcome(String outcome) {
        if (outcome == null || !AuditOutcomes.ALLOWED.contains(outcome.trim())) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_AUDIT_OUTCOME",
                    "Audit outcome must be SUCCESS, DENIED, or FAILED");
        }
        return outcome.trim();
    }

    private static String requireCode(String value, int max, String code, String message) {
        if (value == null || value.isBlank() || value.trim().length() > max) {
            throw new DomainException(HttpStatus.BAD_REQUEST, code, message);
        }
        return value.trim();
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private static String currentRequestId() {
        String traceId = MDC.get("traceId");
        if (traceId != null && !traceId.isBlank()) {
            return limit(traceId.trim(), REQUEST_ID_MAX);
        }
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes instanceof ServletRequestAttributes servletAttributes) {
            String header = servletAttributes.getRequest().getHeader("X-Request-Id");
            if (header != null && !header.isBlank()) {
                return limit(header.trim(), REQUEST_ID_MAX);
            }
        }
        return null;
    }

    private static String limit(String value, int max) {
        if (value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }
}
