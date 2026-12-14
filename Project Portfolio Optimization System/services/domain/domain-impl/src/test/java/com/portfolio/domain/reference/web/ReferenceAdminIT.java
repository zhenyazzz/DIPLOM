package com.portfolio.domain.reference.web;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.portfolio.domain.support.PostgresIntegrationTest;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

class ReferenceAdminIT extends PostgresIntegrationTest {

    private static final String JWT_SECRET = "test-jwt-secret-at-least-32-bytes-long!!";
    private static final String SEEDED_DEPARTMENT_ID = "00000000-0000-4000-8000-000000000101";
    private static final String SEEDED_GOAL_ID = "00000000-0000-4000-8000-000000000201";
    private static final String SEEDED_PERIOD_ID = "00000000-0000-4000-8000-000000000301";
    private static final String SEEDED_MODEL_ID = "00000000-0000-4000-8000-000000000501";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @DynamicPropertySource
    static void grpcUsesAFreePort(DynamicPropertyRegistry registry) {
        registry.add("domain.grpc.port", () -> "0");
    }

    @Test
    void listsSeededDepartmentsForInitiatorAndHidesCurrencyCrud() throws Exception {
        String initiator = token("INITIATOR");

        mockMvc.perform(get("/api/v1/reference/departments").header("Authorization", "Bearer " + initiator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].code").value(hasItem("IT")))
                .andExpect(jsonPath("$[*].code").value(hasItem("FIN")))
                .andExpect(jsonPath("$[*].code").value(hasItem("OPS")));

        mockMvc.perform(get("/api/v1/reference/currencies").header("Authorization", "Bearer " + initiator))
                .andExpect(status().isNotFound());
    }

    @Test
    void unauthenticatedListIsRejected() throws Exception {
        mockMvc.perform(get("/api/v1/reference/departments")).andExpect(status().isUnauthorized());
    }

    @Test
    void initiatorCannotCreateDepartment() throws Exception {
        mockMvc.perform(post("/api/v1/reference/departments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token("INITIATOR"))
                        .content(departmentJson("NOPE", "Nope", null, true)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void adminManagesDepartmentAndCannotHardDeleteReferencedOrCyclicRows() throws Exception {
        String admin = token("ADMIN");
        String code = uniqueCode("DEP");

        MvcResult created = mockMvc.perform(post("/api/v1/reference/departments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + admin)
                        .content(departmentJson(code, "New unit", null, true)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.active").value(true))
                .andReturn();
        String id = JsonPath.read(created.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(get("/api/v1/reference/departments/" + id).header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("New unit"));

        mockMvc.perform(put("/api/v1/reference/departments/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + admin)
                        .content(departmentJson(code, "Renamed unit", null, true)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Renamed unit"));

        mockMvc.perform(post("/api/v1/reference/departments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + admin)
                        .content(departmentJson(code, "Duplicate", null, true)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_CODE"));

        String childCode = uniqueCode("CHILD");
        MvcResult child = mockMvc.perform(post("/api/v1/reference/departments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + admin)
                        .content(departmentJson(childCode, "Child unit", id, true)))
                .andExpect(status().isCreated())
                .andReturn();
        String childId = JsonPath.read(child.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(put("/api/v1/reference/departments/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + admin)
                        .content(departmentJson(code, "Renamed unit", childId, true)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PARENT_CYCLE"));

        mockMvc.perform(delete("/api/v1/reference/departments/" + id).header("Authorization", "Bearer " + admin))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REFERENCE_IN_USE"));

        mockMvc.perform(delete("/api/v1/reference/departments/" + childId).header("Authorization", "Bearer " + admin))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/v1/reference/departments/" + id + "/deactivate")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(get("/api/v1/reference/departments")
                        .param("active", "false")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.active == false)].id").value(hasItem(id)));

        mockMvc.perform(delete("/api/v1/reference/departments/" + id).header("Authorization", "Bearer " + admin))
                .andExpect(status().isNoContent());

        mockMvc.perform(delete("/api/v1/reference/departments/" + SEEDED_DEPARTMENT_ID)
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REFERENCE_IN_USE"));
    }

    @Test
    void adminManagesStrategicGoalsAndKeepsReferencedOnes() throws Exception {
        String admin = token("ADMIN");
        String code = uniqueCode("GOAL");

        mockMvc.perform(get("/api/v1/reference/strategic-goals").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].code").value(hasItem("ALIGN")));

        mockMvc.perform(delete("/api/v1/reference/strategic-goals/" + SEEDED_GOAL_ID)
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REFERENCE_IN_USE"));

        MvcResult created = mockMvc.perform(post("/api/v1/reference/strategic-goals")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + admin)
                        .content("""
                                {"code":"%s","name":"Extra goal","description":"Later","priority":2}
                                """.formatted(code)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.priority").value(2))
                .andExpect(jsonPath("$.active").value(true))
                .andReturn();
        String id = JsonPath.read(created.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(post("/api/v1/reference/strategic-goals/" + id + "/deactivate")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(delete("/api/v1/reference/strategic-goals/" + id).header("Authorization", "Bearer " + admin))
                .andExpect(status().isNoContent());
    }

    @Test
    void adminManagesBudgetPeriodsAndBlocksScenarioReferences() throws Exception {
        String admin = token("ADMIN");
        String code = uniqueCode("FY");

        mockMvc.perform(get("/api/v1/reference/budget-periods").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].code").value(hasItem("FY2026")));

        mockMvc.perform(post("/api/v1/reference/budget-periods")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + admin)
                        .content("""
                                {"code":"BAD","name":"Bad","startsOn":"2027-12-31","endsOn":"2027-01-01"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PERIOD"));

        MvcResult created = mockMvc.perform(post("/api/v1/reference/budget-periods")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + admin)
                        .content("""
                                {"code":"%s","name":"Next","startsOn":"2027-01-01","endsOn":"2027-12-31"}
                                """.formatted(code)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andReturn();
        String id = JsonPath.read(created.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(put("/api/v1/reference/budget-periods/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + admin)
                        .content("""
                                {"code":"%s","name":"Next closed","startsOn":"2027-01-01","endsOn":"2027-12-31","status":"CLOSED"}
                                """.formatted(code)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));

        mockMvc.perform(delete("/api/v1/reference/budget-periods/" + id).header("Authorization", "Bearer " + admin))
                .andExpect(status().isNoContent());

        jdbc.update(
                """
                INSERT INTO domain.scenarios (
                    id, code, name, budget_period_id, scoring_model_id, total_budget, status, created_by
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """,
                UUID.randomUUID(),
                uniqueCode("SCN"),
                "Locks seeded period",
                UUID.fromString(SEEDED_PERIOD_ID),
                UUID.fromString(SEEDED_MODEL_ID),
                new BigDecimal("1000.0000"),
                "DRAFT",
                UUID.randomUUID());

        mockMvc.perform(delete("/api/v1/reference/budget-periods/" + SEEDED_PERIOD_ID)
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REFERENCE_IN_USE"));
    }

    private static String departmentJson(String code, String name, String parentId, boolean active) {
        String parent = parentId == null ? "null" : "\"" + parentId + "\"";
        return """
                {"code":"%s","name":"%s","parentId":%s,"active":%s}
                """.formatted(code, name, parent, active);
    }

    private static String uniqueCode(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    private static String token(String role) {
        try {
            Instant now = Instant.now();
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .subject(UUID.randomUUID().toString())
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
