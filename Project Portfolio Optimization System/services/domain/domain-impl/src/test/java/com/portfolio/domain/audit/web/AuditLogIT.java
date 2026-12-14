package com.portfolio.domain.audit.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.portfolio.domain.audit.service.AuditService;
import com.portfolio.domain.audit.support.AuditOutcomes;
import com.portfolio.domain.support.PostgresIntegrationTest;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

class AuditLogIT extends PostgresIntegrationTest {

    private static final String JWT_SECRET = "test-jwt-secret-at-least-32-bytes-long!!";
    private static final String DEPARTMENT_ID = "00000000-0000-4000-8000-000000000101";
    private static final String GOAL_ID = "00000000-0000-4000-8000-000000000201";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuditService audit;

    @DynamicPropertySource
    static void kafkaProducerDoesNotBlock(DynamicPropertyRegistry registry) {
        registry.add("spring.kafka.producer.properties.max.block.ms", () -> "1000");
    }

    @Test
    void lifecycleTransitionsAreListedWithFilters() throws Exception {
        UUID initiatorId = UUID.randomUUID();
        UUID expertId = UUID.randomUUID();
        UUID decisionMakerId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();
        String initiator = token(initiatorId, "INITIATOR");
        String expert = token(expertId, "EXPERT_ANALYST");
        String decisionMaker = token(decisionMakerId, "DECISION_MAKER");
        String admin = token(adminId, "ADMIN");

        String approvedId = registerAndSubmit(initiator, uniqueCode("PRJ-AUD-A"));
        mockMvc.perform(post("/api/v1/projects/" + approvedId + "/start-review")
                        .header("Authorization", "Bearer " + expert))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/projects/" + approvedId + "/complete-evaluation")
                        .header("Authorization", "Bearer " + expert))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/projects/" + approvedId + "/approve")
                        .header("Authorization", "Bearer " + decisionMaker))
                .andExpect(status().isOk());

        String rejectedId = registerAndSubmit(initiator, uniqueCode("PRJ-AUD-R"));
        mockMvc.perform(post("/api/v1/projects/" + rejectedId + "/reject")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + decisionMaker)
                        .content("{\"reason\":\"budget too high\"}"))
                .andExpect(status().isOk());

        String archivedId = register(initiator, uniqueCode("PRJ-AUD-Z"));
        mockMvc.perform(post("/api/v1/projects/" + archivedId + "/archive")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/audit")
                        .param("entityType", "PROJECT")
                        .param("entityId", approvedId)
                        .param("actor", decisionMakerId.toString())
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].action").value("PROJECT_APPROVED"))
                .andExpect(jsonPath("$[0].outcome").value("SUCCESS"))
                .andExpect(jsonPath("$[0].actorId").value(decisionMakerId.toString()))
                .andExpect(jsonPath("$[0].entityType").value("PROJECT"))
                .andExpect(jsonPath("$[0].payload.toStatus").value("APPROVED_FOR_PORTFOLIO"));

        mockMvc.perform(get("/api/v1/audit")
                        .param("entityId", approvedId)
                        .param("actor", initiatorId.toString())
                        .header("Authorization", "Bearer " + decisionMaker))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].action").value("PROJECT_SUBMITTED"));

        mockMvc.perform(get("/api/v1/audit")
                        .param("entityId", rejectedId)
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.action == 'PROJECT_REJECTED')].payload.reason", hasItem("budget too high")))
                .andExpect(jsonPath("$[?(@.action == 'PROJECT_SUBMITTED')]", hasSize(1)));

        mockMvc.perform(get("/api/v1/audit")
                        .param("entityId", archivedId)
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].action").value("PROJECT_ARCHIVED"));

        Instant windowStart = Instant.now().minusSeconds(600);
        Instant windowEnd = Instant.now().plusSeconds(600);
        mockMvc.perform(get("/api/v1/audit")
                        .param("entityId", archivedId)
                        .param("from", windowStart.toString())
                        .param("to", windowEnd.toString())
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        mockMvc.perform(get("/api/v1/audit")
                        .param("entityId", archivedId)
                        .param("from", Instant.now().plusSeconds(3600).toString())
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        mockMvc.perform(get("/api/v1/audit")
                        .param("from", "2026-02-01T00:00:00Z")
                        .param("to", "2026-01-01T00:00:00Z")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_RANGE"));

        mockMvc.perform(get("/api/v1/audit").header("Authorization", "Bearer " + initiator))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/audit")).andExpect(status().isUnauthorized());
    }

    @Test
    void storedPayloadOmitsPasswordsAndFileContents() throws Exception {
        UUID adminId = UUID.randomUUID();
        UUID entityId = UUID.randomUUID();
        String detail = """
                {
                  "note": "visible note",
                  "password": "p@ssw0rd-value",
                  "fileContent": "BEGIN_FILE_PAYLOAD",
                  "meta": {"file_bytes": "BEGIN_FILE_PAYLOAD_NESTED", "code": "PRJ"}
                }
                """;

        audit.record(adminId, "SENSITIVE_PROBE", "PROJECT", entityId, AuditOutcomes.SUCCESS, detail);

        MvcResult listed = mockMvc.perform(get("/api/v1/audit")
                        .param("entityId", entityId.toString())
                        .header("Authorization", "Bearer " + token(adminId, "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].payload.note").value("visible note"))
                .andExpect(jsonPath("$[0].payload.meta.code").value("PRJ"))
                .andExpect(jsonPath("$[0].payload.password").doesNotExist())
                .andExpect(jsonPath("$[0].payload.fileContent").doesNotExist())
                .andExpect(jsonPath("$[0].payload.meta.file_bytes").doesNotExist())
                .andReturn();

        String body = listed.getResponse().getContentAsString();
        assertThat(body).doesNotContain("p@ssw0rd-value");
        assertThat(body).doesNotContain("BEGIN_FILE_PAYLOAD");
    }

    private String registerAndSubmit(String initiator, String code) throws Exception {
        String projectId = register(initiator, code);
        mockMvc.perform(post("/api/v1/projects/" + projectId + "/submit")
                        .header("Authorization", "Bearer " + initiator))
                .andExpect(status().isOk());
        return projectId;
    }

    private String register(String initiator, String code) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + initiator)
                        .content(registerJson(code)))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(created.getResponse().getContentAsString(), "$.id");
    }

    private static String registerJson(String code) {
        return """
                {
                  "code": "%s",
                  "title": "Audit lifecycle",
                  "departmentId": "%s",
                  "ownerId": "00000000-0000-4000-8000-000000000099",
                  "requestedBudget": "10.00",
                  "goals": [
                    {"goalId": "%s", "level": 3}
                  ]
                }
                """.formatted(code, DEPARTMENT_ID, GOAL_ID);
    }

    private static String uniqueCode(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    private static String token(UUID subject, String role) {
        try {
            Instant now = Instant.now();
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .subject(subject.toString())
                    .claim("role", role)
                    .jwtID(UUID.randomUUID().toString())
                    .issueTime(Date.from(now.minusSeconds(30)))
                    .expirationTime(Date.from(now.plusSeconds(3600)))
                    .build();
            SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
            jwt.sign(new MACSigner(JWT_SECRET.getBytes(StandardCharsets.UTF_8)));
            return jwt.serialize();
        } catch (JOSEException ex) {
            throw new IllegalStateException("Failed to mint test JWT", ex);
        }
    }
}
