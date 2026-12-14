package com.portfolio.domain.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import tools.jackson.databind.json.JsonMapper;
import com.portfolio.domain.audit.entity.AuditLogEntity;
import com.portfolio.domain.audit.repository.AuditLogRepository;
import com.portfolio.domain.audit.service.impl.AuditServiceImpl;
import com.portfolio.domain.audit.support.AuditOutcomes;
import com.portfolio.domain.error.DomainException;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class AuditServiceTest {

    private static final UUID ACTOR_ID = UUID.fromString("00000000-0000-4000-8000-000000000041");
    private static final UUID ENTITY_ID = UUID.fromString("00000000-0000-4000-8000-000000000641");

    @Mock
    private AuditLogRepository auditLog;

    @Test
    void recordDropsPasswordsFileContentsAndOversizedValues() throws Exception {
        AuditServiceImpl service = service();
        String filler = "HUGEFILE" + "A".repeat(AuditPayloadLimit.OVERSIZED);
        String detail = """
                {
                  "note": "visible note",
                  "password": "p@ssw0rd-value",
                  "fileContent": "BEGIN_FILE_PAYLOAD",
                  "bytes": "BEGIN_FILE_PAYLOAD",
                  "meta": {
                    "file_bytes": "BEGIN_FILE_PAYLOAD_NESTED",
                    "code": "PRJ",
                    "attachment": "%s"
                  }
                }
                """.formatted(filler);

        service.record(ACTOR_ID, "PROJECT_SUBMITTED", "PROJECT", ENTITY_ID, AuditOutcomes.SUCCESS, detail);

        AuditLogEntity saved = savedEntry();
        String payload = JsonMapper.shared().writeValueAsString(saved.getPayload());
        assertThat(payload).contains("visible note");
        assertThat(payload).contains("PRJ");
        assertThat(payload).contains("[omitted]");
        assertThat(payload).doesNotContain("p@ssw0rd-value");
        assertThat(payload).doesNotContain("BEGIN_FILE_PAYLOAD");
        assertThat(payload).doesNotContain("HUGEFILE");
        assertThat(saved.getActorId()).isEqualTo(ACTOR_ID);
        assertThat(saved.getEntityId()).isEqualTo(ENTITY_ID);
        assertThat(saved.getOutcome()).isEqualTo(AuditOutcomes.SUCCESS);
        assertThat(saved.getOccurredAt()).isNotNull();
    }

    @Test
    void blankDetailBecomesEmptyObject() throws Exception {
        AuditServiceImpl service = service();

        service.record(null, "PROJECT_ARCHIVED", "PROJECT", ENTITY_ID, AuditOutcomes.SUCCESS, "  ");

        String payload = JsonMapper.shared().writeValueAsString(savedEntry().getPayload());
        assertThat(payload).isEqualTo("{}");
    }

    @Test
    void oversizedPayloadIsReplaced() throws Exception {
        AuditServiceImpl service = service();
        StringBuilder detail = new StringBuilder("{");
        String filler = "B".repeat(2000);
        for (int index = 0; index < 10; index++) {
            if (index > 0) {
                detail.append(',');
            }
            detail.append("\"field").append(index).append("\":\"").append(filler).append('"');
        }
        detail.append('}');

        service.record(ACTOR_ID, "PROJECT_APPROVED", "PROJECT", ENTITY_ID, AuditOutcomes.SUCCESS, detail.toString());

        String payload = JsonMapper.shared().writeValueAsString(savedEntry().getPayload());
        assertThat(payload).contains("payload_exceeds_safe_size");
        assertThat(payload).doesNotContain(filler);
    }

    @Test
    void rejectsSecretsOutsideAnObjectAndInvalidOutcome() {
        AuditServiceImpl service = service();

        assertThatThrownBy(() -> service.record(
                        ACTOR_ID, "PROJECT_REJECTED", "PROJECT", ENTITY_ID, "MAYBE", "{\"note\":\"ok\"}"))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException error = (DomainException) ex;
                    assertThat(error.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(error.getCode()).isEqualTo("INVALID_AUDIT_OUTCOME");
                });

        assertThatThrownBy(() -> service.record(
                        ACTOR_ID, "PROJECT_REJECTED", "PROJECT", ENTITY_ID, AuditOutcomes.FAILED, "[\"file\"]"))
                .isInstanceOf(DomainException.class)
                .extracting(ex -> ((DomainException) ex).getCode())
                .isEqualTo("INVALID_AUDIT_PAYLOAD");

        verify(auditLog, never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void storesTruncatedRequestIdFromTrace() {
        AuditServiceImpl service = service();
        String traceId = "trace-" + "x".repeat(120);
        MDC.put("traceId", traceId);
        try {
            service.record(ACTOR_ID, "PROJECT_SUBMITTED", "PROJECT", ENTITY_ID, AuditOutcomes.SUCCESS, "{}");
        } finally {
            MDC.remove("traceId");
        }

        AuditLogEntity saved = savedEntry();
        assertThat(saved.getRequestId()).hasSize(100);
        assertThat(saved.getRequestId()).startsWith("trace-");
    }

    @Test
    void rejectsInvertedTimeRange() {
        AuditServiceImpl service = service();
        Instant from = Instant.parse("2026-02-01T00:00:00Z");
        Instant to = Instant.parse("2026-01-01T00:00:00Z");

        assertThatThrownBy(() -> service.list(null, null, null, from, to))
                .isInstanceOf(DomainException.class)
                .extracting(ex -> ((DomainException) ex).getCode())
                .isEqualTo("INVALID_RANGE");
    }

    private AuditServiceImpl service() {
        return new AuditServiceImpl(auditLog, JsonMapper.shared());
    }

    private AuditLogEntity savedEntry() {
        ArgumentCaptor<AuditLogEntity> captor = ArgumentCaptor.forClass(AuditLogEntity.class);
        verify(auditLog).save(captor.capture());
        return captor.getValue();
    }

    private static final class AuditPayloadLimit {
        private static final int OVERSIZED = 2001;

        private AuditPayloadLimit() {}
    }
}
