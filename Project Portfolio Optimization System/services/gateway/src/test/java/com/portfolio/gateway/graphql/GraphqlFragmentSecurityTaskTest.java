package com.portfolio.gateway.graphql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.portfolio.gateway.catalog.stub.StubDomainProjectCatalog;
import com.portfolio.gateway.security.IdentitySessionClient;
import com.portfolio.gateway.support.TestJwt;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class GraphqlFragmentSecurityTaskTest {

    private static final HttpClient CLIENT = HttpClient.newHttpClient();
    private static final String LEDGER_ID = "00000000-0000-4000-8000-000000000602";

    private static final String PROJECTS_VIA_FRAGMENT_SPREAD =
            "{\"query\":\"fragment ProjectsFields on Query { projects { code } } query TaskProjects { ...ProjectsFields }\"}";

    private static final String PROJECTS_VIA_FRAGMENT_CHAIN =
            "{\"query\":\"fragment LeafProjects on Query { projects { code } } fragment MidProjects on Query { ...LeafProjects } query TaskProjectsChain { ...MidProjects }\"}";

    private static final String ARCHIVE_VIA_INLINE_FRAGMENT =
            "{\"query\":\"mutation TaskArchive($id: ID!) { ... on Mutation { archiveInitiative(id: $id) { code status } } }\",\"variables\":{\"id\":\"%s\"}}"
                    .formatted(LEDGER_ID);

    private static final String ARCHIVE_VIA_FRAGMENT_SPREAD =
            "{\"query\":\"fragment ArchiveFields on Mutation { archiveInitiative(id: $id) { code status } } mutation TaskArchiveSpread($id: ID!) { ...ArchiveFields }\",\"variables\":{\"id\":\"%s\"}}"
                    .formatted(LEDGER_ID);

    private static final String ARCHIVE_VIA_FRAGMENT_CHAIN =
            "{\"query\":\"fragment LeafArchive on Mutation { archiveInitiative(id: $id) { code status } } fragment MidArchive on Mutation { ...LeafArchive } mutation TaskArchiveChain($id: ID!) { ...MidArchive }\",\"variables\":{\"id\":\"%s\"}}"
                    .formatted(LEDGER_ID);

    private static final String DIRECT_PROJECTS_QUERY = "{\"query\":\"query { projects { code } }\"}";

    @LocalServerPort
    int port;

    @Autowired
    StubDomainProjectCatalog catalog;

    @MockitoBean
    IdentitySessionClient identitySessionClient;

    @BeforeEach
    void defaultSessionActive() {
        catalog.reset();
        when(identitySessionClient.isSessionActive(anyString())).thenReturn(true);
    }

    @Test
    void fragmentSpreadProjectsWithoutBearerReturnsUnauthorized() throws Exception {
        HttpResponse<String> response = post(PROJECTS_VIA_FRAGMENT_SPREAD, null);

        assertThat(response.statusCode()).isEqualTo(200);
        assertUnauthorized(response.body());
        assertThat(response.body()).contains("Authentication required");
    }

    @Test
    void fragmentChainProjectsWithoutBearerReturnsUnauthorized() throws Exception {
        HttpResponse<String> response = post(PROJECTS_VIA_FRAGMENT_CHAIN, null);

        assertThat(response.statusCode()).isEqualTo(200);
        assertUnauthorized(response.body());
        assertThat(response.body()).contains("Authentication required");
    }

    @Test
    void inlineFragmentArchiveWithoutBearerReturnsUnauthorized() throws Exception {
        HttpResponse<String> response = post(ARCHIVE_VIA_INLINE_FRAGMENT, null);

        assertThat(response.statusCode()).isEqualTo(200);
        assertUnauthorized(response.body());
        assertThat(response.body()).contains("Authentication required");
    }

    @Test
    void fragmentSpreadArchiveWithInactiveSessionReturnsUnauthorized() throws Exception {
        String token = TestJwt.roleToken(UUID.randomUUID(), "ADMIN");
        when(identitySessionClient.isSessionActive(token)).thenReturn(false);

        HttpResponse<String> response = post(ARCHIVE_VIA_FRAGMENT_SPREAD, token);

        assertThat(response.statusCode()).isEqualTo(200);
        assertUnauthorized(response.body());
        assertThat(response.body()).contains("Access session is not active");
    }

    @Test
    void fragmentChainArchiveWithInactiveSessionReturnsUnauthorized() throws Exception {
        String token = TestJwt.roleToken(UUID.randomUUID(), "ADMIN");
        when(identitySessionClient.isSessionActive(token)).thenReturn(false);

        HttpResponse<String> response = post(ARCHIVE_VIA_FRAGMENT_CHAIN, token);

        assertThat(response.statusCode()).isEqualTo(200);
        assertUnauthorized(response.body());
        assertThat(response.body()).contains("Access session is not active");
    }

    @Test
    void fragmentSpreadArchiveWithWrongRoleReturnsForbidden() throws Exception {
        String token = TestJwt.roleToken(UUID.randomUUID(), "INITIATOR");

        HttpResponse<String> response = post(ARCHIVE_VIA_FRAGMENT_SPREAD, token);

        assertThat(response.statusCode()).isEqualTo(200);
        assertForbidden(response.body());
        assertThat(response.body()).contains("archiveInitiative");
    }

    @Test
    void fragmentChainArchiveWithWrongRoleReturnsForbidden() throws Exception {
        String token = TestJwt.roleToken(UUID.randomUUID(), "EXPERT_ANALYST");

        HttpResponse<String> response = post(ARCHIVE_VIA_FRAGMENT_CHAIN, token);

        assertThat(response.statusCode()).isEqualTo(200);
        assertForbidden(response.body());
        assertThat(response.body()).contains("archiveInitiative");
    }

    @Test
    void directProjectsStillRequireActiveSession() throws Exception {
        String token = TestJwt.roleToken(UUID.randomUUID(), "INITIATOR");
        when(identitySessionClient.isSessionActive(token)).thenReturn(false);

        HttpResponse<String> response = post(DIRECT_PROJECTS_QUERY, token);

        assertThat(response.statusCode()).isEqualTo(200);
        assertUnauthorized(response.body());
        assertThat(response.body()).contains("Access session is not active");
    }

    @Test
    void fragmentSpreadArchiveWithAdminAndActiveSessionSucceeds() throws Exception {
        String token = TestJwt.roleToken(UUID.randomUUID(), "ADMIN");

        HttpResponse<String> response = post(ARCHIVE_VIA_FRAGMENT_SPREAD, token);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("PRJ-LEDGER").contains("ARCHIVED").doesNotContain("errors");
    }

    private static void assertUnauthorized(String body) {
        assertThat(body).contains("UNAUTHORIZED");
        assertThat(body).containsAnyOf("\"code\":\"UNAUTHORIZED\"", "\"code\": \"UNAUTHORIZED\"");
    }

    private static void assertForbidden(String body) {
        assertThat(body).contains("FORBIDDEN");
        assertThat(body).containsAnyOf("\"code\":\"FORBIDDEN\"", "\"code\": \"FORBIDDEN\"");
    }

    private HttpResponse<String> post(String json, String bearer) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + "/graphql"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json));
        if (bearer != null) {
            builder.header("Authorization", "Bearer " + bearer);
        }
        return CLIENT.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }
}
