package com.portfolio.domain.project.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.jayway.jsonpath.PathNotFoundException;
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
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

class ProjectRegistrationRulesTaskIT extends PostgresIntegrationTest {

    private static final String JWT_SECRET = "test-jwt-secret-at-least-32-bytes-long!!";
    private static final String DEPARTMENT_ID = "00000000-0000-4000-8000-000000000101";
    private static final String GOAL_ID = "00000000-0000-4000-8000-000000000201";
    private static final String SEEDED_SUBMITTED_ID = "00000000-0000-4000-8000-000000000611";
    private static final String SEEDED_UNDER_REVIEW_ID = "00000000-0000-4000-8000-000000000612";

    @Autowired
    private MockMvc mockMvc;

    @DynamicPropertySource
    static void kafkaProducerDoesNotBlock(DynamicPropertyRegistry registry) {
        registry.add("spring.kafka.producer.properties.max.block.ms", () -> "1000");
    }

    @Test
    void registerRejectsBudgetScaleAboveFour() throws Exception {
        String initiator = token(UUID.randomUUID(), "INITIATOR");
        String code = uniqueCode("PRJ-BAD");

        mockMvc.perform(post("/api/v1/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + initiator)
                        .content(registerJson(code, "1.12345")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_BUDGET"));

        mockMvc.perform(get("/api/v1/projects")
                        .param("excludeArchived", "false")
                        .header("Authorization", "Bearer " + initiator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.code == '" + code + "')]").isEmpty());
    }

    @Test
    void registerAcceptsScaleFour() throws Exception {
        String initiator = token(UUID.randomUUID(), "INITIATOR");
        String code = uniqueCode("PRJ-OK4");

        mockMvc.perform(post("/api/v1/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + initiator)
                        .content(registerJson(code, "1.1234")))
                .andExpect(status().isCreated());
    }

    @Test
    void registerAcceptsTrailingZerosAsScaleOne() throws Exception {
        String initiator = token(UUID.randomUUID(), "INITIATOR");
        String code = uniqueCode("PRJ-TRIM");

        MvcResult created = mockMvc.perform(post("/api/v1/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + initiator)
                        .content(registerJson(code, "10.10000")))
                .andExpect(status().isCreated())
                .andReturn();

        Object rawBudget = JsonPath.read(created.getResponse().getContentAsString(), "$.requestedBudget");
        BigDecimal budget = new BigDecimal(rawBudget.toString());
        assertThat(budget.compareTo(new BigDecimal("10.1"))).isZero();
    }

    @Test
    void concurrentRegisterWithSameCodeYieldsOneRowAndDuplicateCode() throws Exception {
        String initiator = token(UUID.randomUUID(), "INITIATOR");
        String code = uniqueCode("PRJ-RACE");
        String body = registerJson(code, "10");
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Callable<MvcResult>> tasks = new ArrayList<>();
            for (int attempt = 0; attempt < 8; attempt++) {
                tasks.add(() -> mockMvc.perform(post("/api/v1/projects")
                                .contentType(MediaType.APPLICATION_JSON)
                                .header("Authorization", "Bearer " + initiator)
                                .content(body))
                        .andReturn());
            }
            List<Future<MvcResult>> futures = pool.invokeAll(tasks);
            List<MvcResult> results = new ArrayList<>();
            for (Future<MvcResult> future : futures) {
                results.add(future.get());
            }

            int created = 0;
            for (MvcResult result : results) {
                int httpStatus = result.getResponse().getStatus();
                if (httpStatus == 201) {
                    created++;
                    continue;
                }
                assertThat(httpStatus).isEqualTo(409);
                String payload = result.getResponse().getContentAsString();
                assertThat((Object) JsonPath.read(payload, "$.code")).isEqualTo("DUPLICATE_CODE");
            }
            assertThat(created).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }

        mockMvc.perform(get("/api/v1/projects")
                        .param("excludeArchived", "false")
                        .header("Authorization", "Bearer " + initiator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.code == '" + code + "')]").value(hasSize(1)));
    }

    @Test
    void returnPersistsStatusReason() throws Exception {
        String decisionMaker = token(UUID.randomUUID(), "DECISION_MAKER");

        mockMvc.perform(post("/api/v1/projects/" + SEEDED_SUBMITTED_ID + "/return")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + decisionMaker)
                        .content("{\"reason\":\"need details\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RETURNED_FOR_REVISION"))
                .andExpect(jsonPath("$.statusReason").value("need details"));

        mockMvc.perform(get("/api/v1/projects/" + SEEDED_SUBMITTED_ID)
                        .header("Authorization", "Bearer " + decisionMaker))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RETURNED_FOR_REVISION"))
                .andExpect(jsonPath("$.statusReason").value("need details"));
    }

    @Test
    void submitAfterReturnClearsStatusReason() throws Exception {
        UUID ownerId = UUID.randomUUID();
        String owner = token(ownerId, "INITIATOR");
        String decisionMaker = token(UUID.randomUUID(), "DECISION_MAKER");
        String code = uniqueCode("PRJ-CLR");

        MvcResult created = mockMvc.perform(post("/api/v1/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + owner)
                        .content(registerJson(code, "10")))
                .andExpect(status().isCreated())
                .andReturn();
        String projectId = JsonPath.read(created.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(post("/api/v1/projects/" + projectId + "/submit")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/projects/" + projectId + "/return")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + decisionMaker)
                        .content("{\"reason\":\"need details\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/projects/" + projectId + "/submit")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk());

        MvcResult fetched = mockMvc.perform(get("/api/v1/projects/" + projectId)
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andReturn();
        assertThat(statusReasonOrNull(fetched.getResponse().getContentAsString())).isNull();
    }

    @Test
    void blankReasonIsReturnedAsJsonNull() throws Exception {
        String decisionMaker = token(UUID.randomUUID(), "DECISION_MAKER");

        mockMvc.perform(post("/api/v1/projects/" + SEEDED_UNDER_REVIEW_ID + "/reject")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + decisionMaker)
                        .content("{\"reason\":\"   \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.statusReason").value(nullValue()));

        mockMvc.perform(get("/api/v1/projects/" + SEEDED_UNDER_REVIEW_ID)
                        .header("Authorization", "Bearer " + decisionMaker))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusReason").value(nullValue()));
    }

    private static Object statusReasonOrNull(String json) {
        try {
            return JsonPath.read(json, "$.statusReason");
        } catch (PathNotFoundException missing) {
            return null;
        }
    }

    private static String registerJson(String code, String requestedBudget) {
        return """
                {
                  "code": "%s",
                  "title": "Registration rules",
                  "departmentId": "%s",
                  "ownerId": "00000000-0000-4000-8000-000000000099",
                  "requestedBudget": "%s",
                  "goals": [
                    {"goalId": "%s", "level": 3}
                  ]
                }
                """.formatted(code, DEPARTMENT_ID, requestedBudget, GOAL_ID);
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
