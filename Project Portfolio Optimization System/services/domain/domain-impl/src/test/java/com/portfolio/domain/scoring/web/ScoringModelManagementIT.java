package com.portfolio.domain.scoring.web;

import static org.hamcrest.Matchers.hasItem;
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

class ScoringModelManagementIT extends PostgresIntegrationTest {

    private static final String JWT_SECRET = "test-jwt-secret-at-least-32-bytes-long!!";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void initiatorCannotManageCriteria() throws Exception {
        mockMvc.perform(post("/api/v1/criteria")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token(UUID.randomUUID(), "INITIATOR"))
                        .content(criterionJson("BLOCKED", "MAX", true)))
                .andExpect(status().isForbidden());
    }

    @Test
    void criterionCanBeCreatedUpdatedAndHiddenAfterDeactivate() throws Exception {
        String admin = token(UUID.randomUUID(), "ADMIN");
        String code = uniqueCode("CRIT");

        MvcResult created = mockMvc.perform(post("/api/v1/criteria")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + admin)
                        .content(criterionJson(code, "MAX", true)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.mandatory").value(true))
                .andExpect(jsonPath("$.active").value(true))
                .andReturn();
        String id = JsonPath.read(created.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(put("/api/v1/criteria/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + admin)
                        .content(criterionJson(code, "MIN", false)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.direction").value("MIN"))
                .andExpect(jsonPath("$.mandatory").value(false));

        mockMvc.perform(post("/api/v1/criteria/" + id + "/deactivate")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(get("/api/v1/criteria")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.code == '" + code + "')]").isEmpty());
    }

    @Test
    void modelActivatesOnlyWhenWeightsSumToOneAndRetiresPreviousVersion() throws Exception {
        String analyst = token(UUID.randomUUID(), "EXPERT_ANALYST");
        String code = uniqueCode("SAW");
        String fitCode = uniqueCode("FIT");
        String npvCode = uniqueCode("NPV");
        String fitId = createCriterion(analyst, fitCode, "MAX", true);
        String npvId = createCriterion(analyst, npvCode, "MAX", true);

        MvcResult first = mockMvc.perform(post("/api/v1/scoring-models")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + analyst)
                        .content(modelJson(code, "1", fitId, "MIN", false)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.versionNo").value(1))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.weights[0].direction").value("MIN"))
                .andExpect(jsonPath("$.weights[0].mandatory").value(false))
                .andReturn();
        String firstId = JsonPath.read(first.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(post("/api/v1/scoring-models/" + firstId + "/activate")
                        .header("Authorization", "Bearer " + analyst))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        MvcResult second = mockMvc.perform(post("/api/v1/scoring-models")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + analyst)
                        .content(twoWeightModelJson(code, "0.4", fitId, "0.4", npvId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.versionNo").value(2))
                .andReturn();
        String secondId = JsonPath.read(second.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(post("/api/v1/scoring-models/" + secondId + "/activate")
                        .header("Authorization", "Bearer " + analyst))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("WEIGHTS_NOT_NORMALIZED"));

        mockMvc.perform(get("/api/v1/scoring-models/" + secondId)
                        .header("Authorization", "Bearer " + analyst))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"));

        MvcResult third = mockMvc.perform(post("/api/v1/scoring-models")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + analyst)
                        .content(twoWeightModelJson(code, "0.6", fitId, "0.4000005", npvId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.versionNo").value(3))
                .andReturn();
        String thirdId = JsonPath.read(third.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(post("/api/v1/scoring-models/" + thirdId + "/activate")
                        .header("Authorization", "Bearer " + analyst))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        mockMvc.perform(get("/api/v1/scoring-models/" + firstId)
                        .header("Authorization", "Bearer " + analyst))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RETIRED"));

        mockMvc.perform(get("/api/v1/criteria")
                        .header("Authorization", "Bearer " + analyst))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.code == '" + fitCode + "')].direction").value(hasItem("MIN")))
                .andExpect(jsonPath("$[?(@.code == '" + fitCode + "')].mandatory").value(hasItem(false)));
    }

    private static String criterionJson(String code, String direction, boolean mandatory) {
        return """
                {
                  "code": "%s",
                  "name": "Criterion %s",
                  "valueType": "RATING",
                  "direction": "%s",
                  "source": "MANUAL",
                  "normalizationMethod": "MIN_MAX",
                  "mandatory": %s
                }
                """.formatted(code, code, direction, mandatory);
    }

    private static String modelJson(String code, String weight, String criterionId, String direction, Boolean mandatory) {
        String directionField = direction == null ? "" : ", \"direction\": \"" + direction + "\"";
        String mandatoryField = mandatory == null ? "" : ", \"mandatory\": " + mandatory;
        return """
                {
                  "code": "%s",
                  "name": "Model %s",
                  "weights": [
                    {"criterionId": "%s", "weight": %s%s%s}
                  ]
                }
                """.formatted(code, code, criterionId, weight, directionField, mandatoryField);
    }

    private String createCriterion(String token, String code, String direction, boolean mandatory) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/criteria")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(criterionJson(code, direction, mandatory)))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(created.getResponse().getContentAsString(), "$.id");
    }

    private static String twoWeightModelJson(
            String code,
            String firstWeight,
            String firstCriterion,
            String secondWeight,
            String secondCriterion) {
        return """
                {
                  "code": "%s",
                  "name": "Model %s",
                  "weights": [
                    {"criterionId": "%s", "weight": %s},
                    {"criterionId": "%s", "weight": %s}
                  ]
                }
                """.formatted(code, code, firstCriterion, firstWeight, secondCriterion, secondWeight);
    }

    private static String uniqueCode(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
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
