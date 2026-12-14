package com.portfolio.domain.portfolio.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.portfolio.contracts.calc.BinaryItem;
import com.portfolio.contracts.calc.OptimizeBinaryRequest;
import com.portfolio.contracts.calc.OptimizeBinaryResponse;
import com.portfolio.contracts.fts.FileMetadata;
import com.portfolio.domain.integration.CalcClient;
import com.portfolio.domain.integration.FileClient;
import com.portfolio.domain.support.PostgresIntegrationTest;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

class PortfolioScenarioIT extends PostgresIntegrationTest {

    private static final String JWT_SECRET = "test-jwt-secret-at-least-32-bytes-long!!";
    private static final String PERIOD = "00000000-0000-4000-8000-000000000301";
    private static final String MODEL = "00000000-0000-4000-8000-000000000501";
    private static final String CRM = "00000000-0000-4000-8000-000000000611";
    private static final String TREASURY = "00000000-0000-4000-8000-000000000613";
    private static final String WMS = "00000000-0000-4000-8000-000000000615";
    private static final String SSO = "00000000-0000-4000-8000-000000000617";
    private static final String COST = "00000000-0000-4000-8000-000000000618";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private CalcClient calc;

    @MockitoBean
    private FileClient files;

    @BeforeEach
    void scoresAndSolver() {
        insertScore(CRM, "0.9000000000", "a");
        insertScore(TREASURY, "0.7000000000", "b");
        insertScore(SSO, "0.5000000000", "c");
        insertScore(WMS, "0.4000000000", "d");
        insertScore(COST, "0.3000000000", "e");
        when(calc.optimize(any())).thenAnswer(invocation -> answer(invocation.getArgument(0)));
        when(files.upload(any(), any(), any(), any(), any())).thenAnswer(invocation -> FileMetadata.newBuilder()
                .setId(UUID.randomUUID().toString())
                .setBucket("REPORTS")
                .setSha256("ab".repeat(32))
                .build());
    }

    @Test
    void scenarioRunApprovalAndReport() throws Exception {
        String admin = token(UUID.randomUUID(), "ADMIN");
        String scenarioId = createScenario(admin, "PF-" + UUID.randomUUID().toString().substring(0, 8));
        addItem(admin, scenarioId, TREASURY, "MANDATORY");
        addItem(admin, scenarioId, CRM, "CANDIDATE");
        addItem(admin, scenarioId, SSO, "CANDIDATE");
        addItem(admin, scenarioId, WMS, "FORBIDDEN");

        mockMvc.perform(get("/api/v1/scenarios/" + scenarioId + "/readiness")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ready").value(true));

        MvcResult accepted = mockMvc.perform(post("/api/v1/scenarios/" + scenarioId + "/runs")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("QUEUED"))
                .andReturn();
        String runId = JsonPath.read(accepted.getResponse().getContentAsString(), "$.id");
        String terminal = waitStatus(admin, runId);
        org.assertj.core.api.Assertions.assertThat(terminal).isEqualTo("OPTIMAL");

        mockMvc.perform(put("/api/v1/scenarios/" + scenarioId + "/constraints")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + admin)
                        .content("{\"totalBudget\":6000000,\"maxProjects\":3}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/runs/" + runId)
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("STALE"));
        mockMvc.perform(post("/api/v1/scenarios/" + scenarioId + "/approvals")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + admin)
                        .content("{\"runId\":\"" + runId + "\",\"decision\":\"APPROVED\",\"comment\":\"too late\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STALE_RUN"));

        MvcResult second = mockMvc.perform(post("/api/v1/scenarios/" + scenarioId + "/runs")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isAccepted())
                .andReturn();
        String freshRun = JsonPath.read(second.getResponse().getContentAsString(), "$.id");
        org.assertj.core.api.Assertions.assertThat(waitStatus(admin, freshRun)).isEqualTo("OPTIMAL");

        mockMvc.perform(post("/api/v1/scenarios/" + scenarioId + "/approvals")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + admin)
                        .content("{\"runId\":\"" + freshRun + "\",\"decision\":\"APPROVED\",\"comment\":\"беру этот набор\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.decision").value("APPROVED"))
                .andExpect(jsonPath("$.comment").value("беру этот набор"));
        mockMvc.perform(get("/api/v1/scenarios/" + scenarioId)
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        mockMvc.perform(post("/api/v1/runs/" + freshRun + "/reports")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.composition[?(@.departmentCode == 'IT')]").isNotEmpty())
                .andExpect(jsonPath("$.byDepartment[?(@.departmentCode == 'FIN')].projectCount", hasItem(1)));
        mockMvc.perform(get("/api/v1/reports")
                        .param("runId", freshRun)
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].runId").value(freshRun))
                .andExpect(jsonPath("$[0].excluded").isArray());
    }

    @Test
    void rejectsContradictoryFlagsAndBrokenDependency() throws Exception {
        String admin = token(UUID.randomUUID(), "ADMIN");
        String scenarioId = createScenario(admin, "BAD-" + UUID.randomUUID().toString().substring(0, 8));
        mockMvc.perform(post("/api/v1/scenarios/" + scenarioId + "/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + admin)
                        .content("{\"projectId\":\"" + CRM + "\",\"mandatory\":true,\"forbidden\":true}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CONTRADICTORY_FLAGS"));

        String other = createScenario(admin, "DEP-" + UUID.randomUUID().toString().substring(0, 8));
        addItem(admin, other, COST, "CANDIDATE");
        addItem(admin, other, WMS, "CANDIDATE");
        jdbc.update(
                """
                INSERT INTO domain.project_links (id, from_project_id, to_project_id, link_type)
                VALUES (CAST(? AS uuid), CAST(? AS uuid), CAST(? AS uuid), 'DEPENDENCY')
                ON CONFLICT DO NOTHING
                """,
                UUID.randomUUID().toString(),
                COST,
                WMS);
        MvcResult accepted = mockMvc.perform(post("/api/v1/scenarios/" + other + "/runs")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isAccepted())
                .andReturn();
        String runId = JsonPath.read(accepted.getResponse().getContentAsString(), "$.id");
        org.assertj.core.api.Assertions.assertThat(waitStatus(admin, runId)).isEqualTo("FAILED");
        mockMvc.perform(get("/api/v1/runs/" + runId)
                        .header("Authorization", "Bearer " + admin))
                .andExpect(jsonPath("$.errorCode").value("DEPENDENCY_VIOLATED"));
    }

    private String createScenario(String token, String code) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/scenarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content("""
                                {
                                  "code": "%s",
                                  "name": "Портфель %s",
                                  "budgetPeriodId": "%s",
                                  "scoringModelId": "%s",
                                  "totalBudget": 5000000,
                                  "maxProjects": 3
                                }
                                """.formatted(code, code, PERIOD, MODEL)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.maxProjects").value(3))
                .andReturn();
        return JsonPath.read(created.getResponse().getContentAsString(), "$.id");
    }

    private void addItem(String token, String scenarioId, String projectId, String flag) throws Exception {
        mockMvc.perform(post("/api/v1/scenarios/" + scenarioId + "/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content("{\"projectId\":\"" + projectId + "\",\"selectionFlag\":\"" + flag + "\"}"))
                .andExpect(status().isOk());
    }

    private String waitStatus(String token, String runId) throws Exception {
        long deadline = System.nanoTime() + java.time.Duration.ofSeconds(20).toNanos();
        String status = "";
        while (System.nanoTime() < deadline) {
            MvcResult result = mockMvc.perform(get("/api/v1/runs/" + runId)
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk())
                    .andReturn();
            status = JsonPath.read(result.getResponse().getContentAsString(), "$.status");
            if (!"QUEUED".equals(status) && !"RUNNING".equals(status)) {
                return status;
            }
            Thread.sleep(100L);
        }
        return status;
    }

    private void insertScore(String projectId, String score, String suffix) {
        jdbc.update(
                """
                INSERT INTO domain.project_scores (
                    id, project_id, model_id, total_score, criterion_contributions, input_fingerprint
                ) VALUES (CAST(? AS uuid), CAST(? AS uuid), CAST(? AS uuid), ?, CAST('{}' AS jsonb), ?)
                ON CONFLICT DO NOTHING
                """,
                UUID.randomUUID().toString(),
                projectId,
                MODEL,
                new BigDecimal(score),
                (suffix + "0".repeat(63)));
    }

    private static OptimizeBinaryResponse answer(OptimizeBinaryRequest request) {
        boolean violation = false;
        BigDecimal used = BigDecimal.ZERO.setScale(4);
        OptimizeBinaryResponse.Builder response = OptimizeBinaryResponse.newBuilder().setStatus("OPTIMAL");
        for (BinaryItem item : request.getItemsList()) {
            boolean take = item.getMandatory()
                    || CRM.equals(item.getId())
                    || COST.equals(item.getId());
            if (COST.equals(item.getId())) {
                violation = true;
            }
            if (violation && !COST.equals(item.getId())) {
                take = false;
            }
            if (!take) {
                continue;
            }
            response.addSelectedIds(item.getId());
            used = used.add(new BigDecimal(item.getCost()));
        }
        if (violation) {
            response.clearSelectedIds();
            response.addSelectedIds(COST);
            used = BigDecimal.ZERO.setScale(4);
            for (BinaryItem item : request.getItemsList()) {
                if (COST.equals(item.getId())) {
                    used = new BigDecimal(item.getCost()).setScale(4);
                }
            }
        }
        return response
                .setObjective("1.60000000")
                .setBudgetUsed(used.setScale(4, java.math.RoundingMode.HALF_UP).toPlainString())
                .build();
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
