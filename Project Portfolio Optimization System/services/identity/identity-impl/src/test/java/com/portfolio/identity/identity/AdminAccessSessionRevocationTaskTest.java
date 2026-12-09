package com.portfolio.identity.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.portfolio.identity.api.identity.UserRole;
import com.portfolio.identity.auth.AccessSessionService;
import com.portfolio.identity.support.PostgresIntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class AdminAccessSessionRevocationTaskTest extends PostgresIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JsonMapper jsonMapper;

    @Autowired
    UserRepository userRepository;

    @Autowired
    RoleRepository roleRepository;

    @Autowired
    AccessSessionService accessSessionService;

    @Test
    void blockUserRevokesRedisAccessSessionsAndActiveEndpointRejectsOldJwt() throws Exception {
        String adminEmail = "admin-access-block@example.com";
        String targetEmail = "target-access-block@example.com";
        String password = "password123";

        register(adminEmail, "Admin Access Block", password);
        promoteToAdmin(adminEmail);
        register(targetEmail, "Target Access Block", password);

        String targetToken = loginAccessToken(targetEmail, password);
        String jti = jtiOf(targetToken);
        assertThat(accessSessionService.isActive(jti)).isTrue();

        mockMvc.perform(get("/api/v1/auth/sessions/active")
                        .header("Authorization", "Bearer " + targetToken))
                .andExpect(status().isOk());

        UUID targetId = userRepository.findByEmailIgnoreCase(targetEmail).orElseThrow().getId();
        String adminToken = loginAccessToken(adminEmail, password);

        mockMvc.perform(put("/api/v1/admin/users/{userId}/blocked", targetId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "blocked": true
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.blocked").value(true));

        assertThat(accessSessionService.isActive(jti)).isFalse();

        mockMvc.perform(get("/api/v1/auth/sessions/active")
                        .header("Authorization", "Bearer " + targetToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void blockUserRevokesEveryActiveAccessSessionForThatUser() throws Exception {
        String adminEmail = "admin-access-block-many@example.com";
        String targetEmail = "target-access-block-many@example.com";
        String password = "password123";

        register(adminEmail, "Admin Access Block Many", password);
        promoteToAdmin(adminEmail);
        register(targetEmail, "Target Access Block Many", password);

        String firstToken = loginAccessToken(targetEmail, password);
        String secondToken = loginAccessToken(targetEmail, password);
        String firstJti = jtiOf(firstToken);
        String secondJti = jtiOf(secondToken);
        assertThat(firstJti).isNotEqualTo(secondJti);
        assertThat(accessSessionService.isActive(firstJti)).isTrue();
        assertThat(accessSessionService.isActive(secondJti)).isTrue();

        UUID targetId = userRepository.findByEmailIgnoreCase(targetEmail).orElseThrow().getId();
        String adminToken = loginAccessToken(adminEmail, password);

        mockMvc.perform(put("/api/v1/admin/users/{userId}/blocked", targetId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "blocked": true
                                }
                                """))
                .andExpect(status().isOk());

        assertThat(accessSessionService.isActive(firstJti)).isFalse();
        assertThat(accessSessionService.isActive(secondJti)).isFalse();

        mockMvc.perform(get("/api/v1/auth/sessions/active")
                        .header("Authorization", "Bearer " + firstToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mockMvc.perform(get("/api/v1/auth/sessions/active")
                        .header("Authorization", "Bearer " + secondToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void changeRoleRevokesRedisAccessSessionsAndActiveEndpointRejectsStaleRoleJwt() throws Exception {
        String adminEmail = "admin-access-role@example.com";
        String targetEmail = "target-access-role@example.com";
        String password = "password123";

        register(adminEmail, "Admin Access Role", password);
        promoteToAdmin(adminEmail);
        register(targetEmail, "Target Access Role", password);

        String targetToken = loginAccessToken(targetEmail, password);
        String jti = jtiOf(targetToken);
        assertThat(accessSessionService.isActive(jti)).isTrue();
        assertThat(accessSessionService.requireActive(jti).role()).isEqualTo("INITIATOR");

        UUID targetId = userRepository.findByEmailIgnoreCase(targetEmail).orElseThrow().getId();
        String adminToken = loginAccessToken(adminEmail, password);

        mockMvc.perform(put("/api/v1/admin/users/{userId}/role", targetId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "role": "EXPERT_ANALYST"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("EXPERT_ANALYST"));

        assertThat(accessSessionService.isActive(jti)).isFalse();

        mockMvc.perform(get("/api/v1/auth/sessions/active")
                        .header("Authorization", "Bearer " + targetToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void activeSessionRejectsBlockedUserEvenIfRedisKeyRemains() throws Exception {
        String email = "blocked-active-check@example.com";
        String password = "password123";
        register(email, "Blocked Active", password);

        String token = loginAccessToken(email, password);
        String jti = jtiOf(token);
        UUID userId = userRepository.findByEmailIgnoreCase(email).orElseThrow().getId();

        UserEntity user = userRepository.findById(userId).orElseThrow();
        user.setBlocked(true);
        userRepository.save(user);

        assertThat(accessSessionService.isActive(jti)).isTrue();

        mockMvc.perform(get("/api/v1/auth/sessions/active")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void activeSessionRejectsWhenSessionRoleDiffersFromCurrentUserRole() throws Exception {
        String email = "stale-role-active@example.com";
        String password = "password123";
        register(email, "Stale Role", password);

        String token = loginAccessToken(email, password);
        String jti = jtiOf(token);
        UUID userId = userRepository.findByEmailIgnoreCase(email).orElseThrow().getId();

        RoleEntity expert = roleRepository.findByCode(UserRole.EXPERT_ANALYST.name()).orElseThrow();
        UserEntity user = userRepository.findById(userId).orElseThrow();
        user.setRole(expert);
        userRepository.save(user);

        assertThat(accessSessionService.requireActive(jti).role()).isEqualTo("INITIATOR");

        mockMvc.perform(get("/api/v1/auth/sessions/active")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    private void register(String email, String displayName, String password) throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "displayName": "%s",
                                  "password": "%s"
                                }
                                """.formatted(email, displayName, password)))
                .andExpect(status().isCreated());
    }

    private void promoteToAdmin(String email) {
        UserEntity user = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        RoleEntity adminRole = roleRepository.findByCode(UserRole.ADMIN.name()).orElseThrow();
        user.setRole(adminRole);
        userRepository.save(user);
    }

    private String loginAccessToken(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "password": "%s"
                                }
                                """.formatted(email, password)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode body = jsonMapper.readTree(result.getResponse().getContentAsString());
        return body.get("accessToken").asString();
    }

    private static String jtiOf(String jwt) {
        String payload = jwt.split("\\.")[1];
        byte[] decoded = java.util.Base64.getUrlDecoder().decode(payload);
        String json = new String(decoded, java.nio.charset.StandardCharsets.UTF_8);
        int start = json.indexOf("\"jti\":\"");
        assertThat(start).isGreaterThanOrEqualTo(0);
        int from = start + "\"jti\":\"".length();
        int end = json.indexOf('"', from);
        return json.substring(from, end);
    }
}
