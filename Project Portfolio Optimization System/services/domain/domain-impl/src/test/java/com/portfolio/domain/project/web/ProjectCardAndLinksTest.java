package com.portfolio.domain.project.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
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
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

class ProjectCardAndLinksTest extends PostgresIntegrationTest {

    private static final String JWT_SECRET = "test-jwt-secret-at-least-32-bytes-long!!";
    private static final String DEPARTMENT_ID = "00000000-0000-4000-8000-000000000101";
    private static final String GOAL_ID = "00000000-0000-4000-8000-000000000201";
    private static final String SEEDED_SUBMITTED_ID = "00000000-0000-4000-8000-000000000611";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void seededCardExposesJustificationDatesRiskAndCurrency() throws Exception {
        String reader = token(UUID.randomUUID(), "INITIATOR");

        mockMvc.perform(get("/api/v1/projects/" + SEEDED_SUBMITTED_ID).header("Authorization", "Bearer " + reader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.businessCase").value("Снижение времени обработки заявок на 30%"))
                .andExpect(jsonPath("$.plannedStart").value("2026-02-01"))
                .andExpect(jsonPath("$.plannedFinish").value("2026-09-30"))
                .andExpect(jsonPath("$.riskCategory").value("MEDIUM"))
                .andExpect(jsonPath("$.currency").value("BYN"))
                .andExpect(jsonPath("$.status").value("SUBMITTED"));
    }

    @Test
    void updateIsLimitedToDraftAndReturnedAndIgnoresStatusEdits() throws Exception {
        UUID ownerId = UUID.randomUUID();
        String owner = token(ownerId, "INITIATOR");
        String other = token(UUID.randomUUID(), "INITIATOR");
        String code = uniqueCode("PRJ-EDIT");
        String projectId = createdId(owner, code);

        mockMvc.perform(put("/api/v1/projects/" + projectId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + owner)
                        .content(updateJson("Черновик v2", "2026-05-01", "2026-11-01", "LOW", null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Черновик v2"))
                .andExpect(jsonPath("$.businessCase").value("Новое обоснование"))
                .andExpect(jsonPath("$.plannedStart").value("2026-05-01"))
                .andExpect(jsonPath("$.riskCategory").value("LOW"))
                .andExpect(jsonPath("$.currency").value("BYN"))
                .andExpect(jsonPath("$.status").value("DRAFT"));

        mockMvc.perform(put("/api/v1/projects/" + projectId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + owner)
                        .content(updateJson("Черновик v2", "2026-05-01", "2026-11-01", "LOW", "DRAFT")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ILLEGAL_STATUS_TRANSITION"));

        mockMvc.perform(put("/api/v1/projects/" + projectId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + other)
                        .content(updateJson("Чужое", "2026-05-01", "2026-11-01", "LOW", null)))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/projects/" + projectId + "/submit").header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/v1/projects/" + projectId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + owner)
                        .content(updateJson("После подачи", "2026-05-01", "2026-11-01", "LOW", null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ILLEGAL_STATUS_TRANSITION"));
    }

    @Test
    void deleteArchivesInsteadOfRemovingTheRow() throws Exception {
        String owner = token(UUID.randomUUID(), "INITIATOR");
        String admin = token(UUID.randomUUID(), "ADMIN");
        String projectId = createdId(owner, uniqueCode("PRJ-DEL"));

        mockMvc.perform(delete("/api/v1/projects/" + projectId).header("Authorization", "Bearer " + owner))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/projects/" + projectId).header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ARCHIVED"));

        mockMvc.perform(get("/api/v1/projects/" + projectId).header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ARCHIVED"));
    }

    @Test
    void searchAndPageComposeWithStatus() throws Exception {
        String owner = token(UUID.randomUUID(), "INITIATOR");
        String code = uniqueCode("PRJ-FIND");
        createdId(owner, code);

        mockMvc.perform(get("/api/v1/projects")
                        .param("q", code.toLowerCase())
                        .param("status", "DRAFT")
                        .param("page", "0")
                        .param("size", "1")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].code").value(code));

        mockMvc.perform(get("/api/v1/projects")
                        .param("q", code)
                        .param("status", "SUBMITTED")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void linksRejectSelfAndCyclesAndNormalizeMutualExclusion() throws Exception {
        String owner = token(UUID.randomUUID(), "INITIATOR");
        String first = createdId(owner, uniqueCode("PRJ-L1"));
        String second = createdId(owner, uniqueCode("PRJ-L2"));

        mockMvc.perform(post("/api/v1/projects/" + first + "/links")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + owner)
                        .content(linkJson(first, "DEPENDENCY")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SELF_LINK"));

        MvcResult created = mockMvc.perform(post("/api/v1/projects/" + first + "/links")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + owner)
                        .content(linkJson(second, "DEPENDENCY")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.linkType").value("DEPENDENCY"))
                .andReturn();
        String linkId = JsonPath.read(created.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(post("/api/v1/projects/" + second + "/links")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + owner)
                        .content(linkJson(first, "DEPENDENCY")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DEPENDENCY_CYCLE"));

        mockMvc.perform(post("/api/v1/projects/" + second + "/links")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + owner)
                        .content(linkJson(first, "mutual_exclusion")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.linkType").value("MUTUAL_EXCLUSION"));

        mockMvc.perform(post("/api/v1/projects/" + first + "/links")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + owner)
                        .content(linkJson(second, "MUTUAL_EXCLUSION")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_LINK"));

        mockMvc.perform(get("/api/v1/projects/" + first + "/links").header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));

        mockMvc.perform(delete("/api/v1/projects/" + first + "/links/" + linkId)
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/projects/" + first + "/links").header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].linkType").value("MUTUAL_EXCLUSION"));
    }

    private String createdId(String owner, String code) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + owner)
                        .content(registerJson(code)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.currency").value("BYN"))
                .andExpect(jsonPath("$.businessCase").value("Обоснование запуска"))
                .andReturn();
        return JsonPath.read(created.getResponse().getContentAsString(), "$.id");
    }

    private static String registerJson(String code) {
        return """
                {
                  "code": "%s",
                  "title": "Карточка %s",
                  "description": "Описание",
                  "businessCase": "Обоснование запуска",
                  "departmentId": "%s",
                  "ownerId": "00000000-0000-4000-8000-000000000099",
                  "requestedBudget": "10.0000",
                  "plannedStart": "2026-04-01",
                  "plannedFinish": "2026-10-01",
                  "riskCategory": "HIGH",
                  "currency": "BYN",
                  "goals": [
                    {"goalId": "%s", "level": 3}
                  ]
                }
                """.formatted(code, code, DEPARTMENT_ID, GOAL_ID);
    }

    private static String updateJson(String title, String start, String finish, String risk, String status) {
        String statusField = status == null ? "" : ",\n  \"status\": \"" + status + "\"";
        return """
                {
                  "title": "%s",
                  "description": "Описание",
                  "businessCase": "Новое обоснование",
                  "departmentId": "%s",
                  "requestedBudget": "12.5000",
                  "plannedStart": "%s",
                  "plannedFinish": "%s",
                  "riskCategory": "%s",
                  "currency": "byn",
                  "goals": [
                    {"goalId": "%s", "level": 4}
                  ]%s
                }
                """.formatted(title, DEPARTMENT_ID, start, finish, risk, GOAL_ID, statusField);
    }

    private static String linkJson(String toProjectId, String linkType) {
        return """
                {"toProjectId":"%s","linkType":"%s"}
                """.formatted(toProjectId, linkType);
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
