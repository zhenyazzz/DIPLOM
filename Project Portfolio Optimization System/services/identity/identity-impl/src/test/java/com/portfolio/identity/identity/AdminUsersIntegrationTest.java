package com.portfolio.identity.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.portfolio.identity.api.identity.UserRole;
import com.portfolio.identity.auth.AccessSessionService;
import com.portfolio.identity.auth.RefreshCookieService;
import com.portfolio.identity.auth.RefreshSessionRepository;
import com.portfolio.identity.support.PostgresIntegrationTest;
import jakarta.servlet.http.Cookie;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class AdminUsersIntegrationTest extends PostgresIntegrationTest {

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

    @Autowired
    RefreshSessionRepository refreshSessionRepository;

    @Test
    void adminCanListUsers_initiatorForbidden() throws Exception {
        String adminEmail = "admin-list@example.com";
        String initiatorEmail = "initiator-list@example.com";
        String password = "password123";

        register(adminEmail, "Admin List", password);
        promoteToAdmin(adminEmail);
        register(initiatorEmail, "Initiator List", password);

        String adminToken = loginAccessToken(adminEmail, password);
        mockMvc.perform(get("/api/v1/admin/users")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.email=='%s')]".formatted(adminEmail)).exists())
                .andExpect(jsonPath("$[?(@.email=='%s')]".formatted(initiatorEmail)).exists());

        String initiatorToken = loginAccessToken(initiatorEmail, password);
        mockMvc.perform(get("/api/v1/admin/users")
                        .header("Authorization", "Bearer " + initiatorToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void blockUser_revokesRefreshAndDeniesLogin() throws Exception {
        String adminEmail = "admin-block@example.com";
        String targetEmail = "target-block@example.com";
        String password = "password123";

        register(adminEmail, "Admin Block", password);
        promoteToAdmin(adminEmail);
        register(targetEmail, "Target Block", password);

        MvcResult targetLogin = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "password": "%s"
                                }
                                """.formatted(targetEmail, password)))
                .andExpect(status().isOk())
                .andReturn();

        Cookie refreshCookie = targetLogin.getResponse().getCookie(RefreshCookieService.COOKIE_NAME);
        assertThat(refreshCookie).isNotNull();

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

        mockMvc.perform(post("/api/v1/auth/refresh").cookie(refreshCookie))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "password": "%s"
                                }
                                """.formatted(targetEmail, password)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void adminCanChangeRole() throws Exception {
        String adminEmail = "admin-role@example.com";
        String targetEmail = "target-role@example.com";
        String password = "password123";

        register(adminEmail, "Admin Role", password);
        promoteToAdmin(adminEmail);
        register(targetEmail, "Target Role", password);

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

        String expertToken = loginAccessToken(targetEmail, password);
        mockMvc.perform(get("/api/v1/users/me")
                        .header("Authorization", "Bearer " + expertToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("EXPERT_ANALYST"));
    }

    @Test
    void deleteUser_removesAccountAndRevokesSessions() throws Exception {
        String adminEmail = "admin-delete@example.com";
        String targetEmail = "target-delete@example.com";
        String password = "password123";

        register(adminEmail, "Admin Delete", password);
        promoteToAdmin(adminEmail);
        register(targetEmail, "Target Delete", password);

        MvcResult targetLogin = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "password": "%s"
                                }
                                """.formatted(targetEmail, password)))
                .andExpect(status().isOk())
                .andReturn();

        Cookie firstRefresh = targetLogin.getResponse().getCookie(RefreshCookieService.COOKIE_NAME);
        assertThat(firstRefresh).isNotNull();
        String firstToken = accessToken(targetLogin);
        String firstJti = jtiOf(firstToken);

        MvcResult rotated = mockMvc.perform(post("/api/v1/auth/refresh").cookie(firstRefresh))
                .andExpect(status().isOk())
                .andReturn();
        Cookie refreshCookie = rotated.getResponse().getCookie(RefreshCookieService.COOKIE_NAME);
        assertThat(refreshCookie).isNotNull();
        String targetToken = accessToken(rotated);
        String rotatedJti = jtiOf(targetToken);
        assertThat(accessSessionService.isActive(firstJti)).isTrue();
        assertThat(accessSessionService.isActive(rotatedJti)).isTrue();

        UUID targetId = userRepository.findByEmailIgnoreCase(targetEmail).orElseThrow().getId();
        String adminToken = loginAccessToken(adminEmail, password);

        mockMvc.perform(delete("/api/v1/admin/users/{userId}", targetId)
                        .header("Authorization", "Bearer " + targetToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(delete("/api/v1/admin/users/{userId}", targetId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        assertThat(userRepository.findById(targetId)).isEmpty();
        assertThat(userRepository.findByEmailIgnoreCase(targetEmail)).isEmpty();
        assertThat(refreshSessionRepository.findAllByUserIdAndRevokedAtIsNull(targetId)).isEmpty();
        assertThat(accessSessionService.isActive(firstJti)).isFalse();
        assertThat(accessSessionService.isActive(rotatedJti)).isFalse();

        mockMvc.perform(get("/api/v1/admin/users/{userId}", targetId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        mockMvc.perform(post("/api/v1/auth/refresh").cookie(refreshCookie))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/auth/sessions/active")
                        .header("Authorization", "Bearer " + targetToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "password": "%s"
                                }
                                """.formatted(targetEmail, password)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        mockMvc.perform(get("/api/v1/admin/users")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.email=='%s')]".formatted(targetEmail)).doesNotExist());
    }

    @Test
    void deleteUser_rejectsLastActiveAdminAndKeepsSessions() throws Exception {
        String email = "last-admin-delete@example.com";
        String password = "password123";

        register(email, "Last Admin Delete", password);
        promoteToAdmin(email);

        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "password": "%s"
                                }
                                """.formatted(email, password)))
                .andExpect(status().isOk())
                .andReturn();

        Cookie refreshCookie = login.getResponse().getCookie(RefreshCookieService.COOKIE_NAME);
        assertThat(refreshCookie).isNotNull();
        String token = accessToken(login);
        String jti = jtiOf(token);
        assertThat(accessSessionService.isActive(jti)).isTrue();

        UUID adminId = userRepository.findByEmailIgnoreCase(email).orElseThrow().getId();
        Map<UUID, Boolean> previousBlocked = new HashMap<>();
        try {
            blockOtherAdmins(adminId, previousBlocked);
            mockMvc.perform(delete("/api/v1/admin/users/{userId}", adminId)
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("CONFLICT"))
                    .andExpect(jsonPath("$.message").value("Cannot demote or block the last active Admin"));

            assertThat(userRepository.findById(adminId)).isPresent();
            assertThat(accessSessionService.isActive(jti)).isTrue();

            mockMvc.perform(post("/api/v1/auth/refresh").cookie(refreshCookie))
                    .andExpect(status().isOk());

            mockMvc.perform(get("/api/v1/users/me")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.email").value(email));
        } finally {
            restoreBlocked(previousBlocked);
        }
    }

    private void blockOtherAdmins(UUID keepId, Map<UUID, Boolean> previous) {
        for (UserEntity user : userRepository.findAll()) {
            if (keepId.equals(user.getId()) || !user.hasRole(UserRole.ADMIN)) {
                continue;
            }
            previous.put(user.getId(), user.isBlocked());
            if (!user.isBlocked()) {
                user.setBlocked(true);
                userRepository.save(user);
            }
        }
    }

    private void restoreBlocked(Map<UUID, Boolean> previous) {
        for (Map.Entry<UUID, Boolean> entry : previous.entrySet()) {
            userRepository.findById(entry.getKey()).ifPresent(user -> {
                user.setBlocked(entry.getValue());
                userRepository.save(user);
            });
        }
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

    private String accessToken(MvcResult result) throws Exception {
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
