package com.portfolio.gateway.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.portfolio.gateway.security.IdentitySessionClient;
import com.portfolio.gateway.support.TestJwt;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ProjectsRestAuthzTaskTest {

    private static final String PROJECT_ID = "00000000-0000-4000-8000-000000000602";
    private static final String CORE_OK_BODY = "{\"ok\":true}";
    private static final AtomicReference<String> LAST_PATH = new AtomicReference<>();
    private static final AtomicBoolean CORE_RUNNING = new AtomicBoolean();
    private static final HttpServer CORE = startCore();
    private static final HttpClient CLIENT =
            HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();

    @LocalServerPort
    int port;

    @MockitoBean
    IdentitySessionClient identitySessionClient;

    @DynamicPropertySource
    static void upstreamRoutes(DynamicPropertyRegistry registry) {
        String upstream = "http://localhost:" + CORE.getAddress().getPort();
        registry.add("IDENTITY_URL", () -> upstream);
        registry.add("DOMAIN_URL", () -> upstream);
        registry.add("FINANCE_URL", () -> upstream);
        registry.add("NOTIFY_URL", () -> upstream);
    }

    @BeforeEach
    void reset() {
        LAST_PATH.set(null);
        when(identitySessionClient.isSessionActive(anyString())).thenReturn(true);
    }

    @AfterAll
    static void stopCore() {
        if (CORE_RUNNING.getAndSet(false)) {
            CORE.stop(0);
        }
    }

    @Test
    void listProjectsWithoutBearerReturns401AndDoesNotHitUpstream() throws Exception {
        HttpResponse<String> response = get("/api/v1/projects", null);

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.body()).contains("UNAUTHORIZED");
        assertThat(LAST_PATH.get()).isNull();
    }

    @Test
    void listProjectsWithInactiveSessionReturns401AndDoesNotHitUpstream() throws Exception {
        String token = TestJwt.roleToken(UUID.randomUUID(), "INITIATOR");
        when(identitySessionClient.isSessionActive(token)).thenReturn(false);

        HttpResponse<String> response = get("/api/v1/projects", token);

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.body()).contains("UNAUTHORIZED");
        assertThat(LAST_PATH.get()).isNull();
    }

    @Test
    void submitWithInactiveSessionReturns401AndDoesNotHitUpstream() throws Exception {
        String token = TestJwt.roleToken(UUID.randomUUID(), "INITIATOR");
        when(identitySessionClient.isSessionActive(token)).thenReturn(false);

        HttpResponse<String> response = post("/api/v1/projects/" + PROJECT_ID + "/submit", token);

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.body()).contains("UNAUTHORIZED");
        assertThat(LAST_PATH.get()).isNull();
    }

    @Test
    void registerRequiresInitiatorOrAdmin() throws Exception {
        String expert = TestJwt.roleToken(UUID.randomUUID(), "EXPERT_ANALYST");

        HttpResponse<String> response = post("/api/v1/projects", expert);

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(response.body()).contains("FORBIDDEN");
        assertThat(LAST_PATH.get()).isNull();
    }

    @Test
    void submitRequiresInitiatorOrAdmin() throws Exception {
        String decisionMaker = TestJwt.roleToken(UUID.randomUUID(), "DECISION_MAKER");

        HttpResponse<String> response = post("/api/v1/projects/" + PROJECT_ID + "/submit", decisionMaker);

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(response.body()).contains("FORBIDDEN");
        assertThat(LAST_PATH.get()).isNull();
    }

    @Test
    void startReviewRequiresExpertOrAdmin() throws Exception {
        String initiator = TestJwt.roleToken(UUID.randomUUID(), "INITIATOR");

        HttpResponse<String> response = post("/api/v1/projects/" + PROJECT_ID + "/start-review", initiator);

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(response.body()).contains("FORBIDDEN");
        assertThat(LAST_PATH.get()).isNull();
    }

    @Test
    void completeEvaluationRequiresExpertOrAdmin() throws Exception {
        String decisionMaker = TestJwt.roleToken(UUID.randomUUID(), "DECISION_MAKER");

        HttpResponse<String> response =
                post("/api/v1/projects/" + PROJECT_ID + "/complete-evaluation", decisionMaker);

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(response.body()).contains("FORBIDDEN");
        assertThat(LAST_PATH.get()).isNull();
    }

    @Test
    void approveRequiresDecisionMakerOrAdmin() throws Exception {
        String expert = TestJwt.roleToken(UUID.randomUUID(), "EXPERT_ANALYST");

        HttpResponse<String> response = post("/api/v1/projects/" + PROJECT_ID + "/approve", expert);

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(response.body()).contains("FORBIDDEN");
        assertThat(LAST_PATH.get()).isNull();
    }

    @Test
    void returnRequiresDecisionMakerOrAdmin() throws Exception {
        String initiator = TestJwt.roleToken(UUID.randomUUID(), "INITIATOR");

        HttpResponse<String> response = post("/api/v1/projects/" + PROJECT_ID + "/return", initiator);

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(response.body()).contains("FORBIDDEN");
        assertThat(LAST_PATH.get()).isNull();
    }

    @Test
    void rejectRequiresDecisionMakerOrAdmin() throws Exception {
        String expert = TestJwt.roleToken(UUID.randomUUID(), "EXPERT_ANALYST");

        HttpResponse<String> response = post("/api/v1/projects/" + PROJECT_ID + "/reject", expert);

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(response.body()).contains("FORBIDDEN");
        assertThat(LAST_PATH.get()).isNull();
    }

    @Test
    void archiveRequiresAdmin() throws Exception {
        String decisionMaker = TestJwt.roleToken(UUID.randomUUID(), "DECISION_MAKER");

        HttpResponse<String> response = post("/api/v1/projects/" + PROJECT_ID + "/archive", decisionMaker);

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(response.body()).contains("FORBIDDEN");
        assertThat(LAST_PATH.get()).isNull();
    }

    @Test
    void archiveWithAdminAndActiveSessionReachesUpstream() throws Exception {
        String admin = TestJwt.roleToken(UUID.randomUUID(), "ADMIN");

        HttpResponse<String> response = post("/api/v1/projects/" + PROJECT_ID + "/archive", admin);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(CORE_OK_BODY);
        assertThat(LAST_PATH.get()).isEqualTo("/api/v1/projects/" + PROJECT_ID + "/archive");
    }

    @Test
    void unarchiveWithAdminAndActiveSessionReachesUpstream() throws Exception {
        String admin = TestJwt.roleToken(UUID.randomUUID(), "ADMIN");

        HttpResponse<String> response = post("/api/v1/projects/" + PROJECT_ID + "/unarchive", admin);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(CORE_OK_BODY);
        assertThat(LAST_PATH.get()).isEqualTo("/api/v1/projects/" + PROJECT_ID + "/unarchive");
    }

    @Test
    void updateProjectWithAdminReachesUpstream() throws Exception {
        String admin = TestJwt.roleToken(UUID.randomUUID(), "ADMIN");

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + "/api/v1/projects/" + PROJECT_ID))
                .header("Authorization", "Bearer " + admin)
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString("{}"))
                .build();
        HttpResponse<String> response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(CORE_OK_BODY);
        assertThat(LAST_PATH.get()).isEqualTo("/api/v1/projects/" + PROJECT_ID);
    }

    @Test
    void unsupportedProjectsMethodReturns403AndDoesNotHitUpstream() throws Exception {
        String admin = TestJwt.roleToken(UUID.randomUUID(), "ADMIN");

        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + "/api/v1/projects/" + PROJECT_ID))
                .header("Authorization", "Bearer " + admin)
                .method("PATCH", HttpRequest.BodyPublishers.ofString("{}"));
        HttpResponse<String> response = CLIENT.send(builder.build(), HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(response.body()).contains("FORBIDDEN");
        assertThat(LAST_PATH.get()).isNull();
    }

    @Test
    void tokenWithoutJtiReturns401AndDoesNotHitUpstream() throws Exception {
        String token = TestJwt.tokenWithoutJti(UUID.randomUUID(), "ADMIN");

        HttpResponse<String> response = get("/api/v1/projects", token);

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.body()).contains("UNAUTHORIZED");
        assertThat(LAST_PATH.get()).isNull();
    }

    @Test
    void malformedBearerReturns401AndDoesNotHitUpstream() throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + "/api/v1/projects"))
                .header("Authorization", "Token not-a-bearer")
                .GET()
                .build();

        HttpResponse<String> response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.body()).contains("UNAUTHORIZED");
        assertThat(LAST_PATH.get()).isNull();
    }

    private HttpResponse<String> get(String path, String bearer) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .GET();
        if (bearer != null) {
            builder.header("Authorization", "Bearer " + bearer);
        }
        return CLIENT.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String path, String bearer) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{}"));
        if (bearer != null) {
            builder.header("Authorization", "Bearer " + bearer);
        }
        return CLIENT.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpServer startCore() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> respond(exchange, 200, CORE_OK_BODY));
            server.start();
            CORE_RUNNING.set(true);
            return server;
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        LAST_PATH.set(exchange.getRequestURI().getPath());
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
}
