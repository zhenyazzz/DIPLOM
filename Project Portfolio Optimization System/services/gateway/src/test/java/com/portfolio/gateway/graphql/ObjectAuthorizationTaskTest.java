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
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ObjectAuthorizationTaskTest {

    private static final HttpClient CLIENT = HttpClient.newHttpClient();
    private static final Pattern STATUS_FIELD = Pattern.compile("\"status\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern INITIATOR_ID_FIELD =
            Pattern.compile("\"initiator\"\\s*:\\s*\\{[^}]*\"id\"\\s*:\\s*\"([^\"]+)\"");
    private static final String LEDGER_ID = "00000000-0000-4000-8000-000000000602";
    private static final String JWT_OWNER_ID = "00000000-0000-4000-8000-000000000001";
    private static final String CLIENT_SPOOF_OWNER_ID = "00000000-0000-4000-8000-000000000099";

    @LocalServerPort
    int port;

    @Autowired
    StubDomainProjectCatalog catalog;

    @MockitoBean
    IdentitySessionClient identitySessionClient;

    @BeforeEach
    void resetCatalog() {
        catalog.reset();
        when(identitySessionClient.isSessionActive(anyString())).thenReturn(true);
    }

    @Test
    void registerInitiativeOwnerComesFromJwtSubjectNotClientOwnerId() throws Exception {
        UUID subject = UUID.fromString(JWT_OWNER_ID);
        String token = TestJwt.roleToken(subject, "INITIATOR");

        HttpResponse<String> registered = post(
                """
                {"query":"mutation($input: RegisterInitiativeInput!) { registerInitiative(input: $input) { code status initiator { id } } }","variables":{"input":{"code":"PRJ-OWN","title":"Owner from JWT","departmentCode":"IT","ownerId":"%s","requestedBudget":"10.0000","goals":[{"goalCode":"ALIGN","level":1}]}}}
                """
                        .formatted(CLIENT_SPOOF_OWNER_ID),
                token);

        assertThat(registered.statusCode()).isEqualTo(200);
        assertThat(registered.body()).doesNotContain("errors");
        assertThat(registered.body()).contains("PRJ-OWN").contains("DRAFT");
        assertThat(registered.body())
                .as("owner must come from JWT sub, not client-supplied ownerId")
                .contains("\"id\":\"" + JWT_OWNER_ID + "\"");
        assertThat(field(registered.body(), INITIATOR_ID_FIELD)).isEqualTo(JWT_OWNER_ID);
        assertThat(registered.body()).doesNotContain(CLIENT_SPOOF_OWNER_ID);
    }

    @Test
    void submitInitiativeForeignOwnerIsForbiddenAndLeavesDraft() throws Exception {
        UUID foreignUser = UUID.fromString("00000000-0000-4000-8000-000000000778");
        String token = TestJwt.roleToken(foreignUser, "INITIATOR");

        HttpResponse<String> before = post(
                """
                {"query":"query($id: ID!) { project(id: $id) { status } }","variables":{"id":"%s"}}
                """
                        .formatted(LEDGER_ID),
                token);
        assertThat(field(before.body(), STATUS_FIELD)).isEqualTo("DRAFT");

        HttpResponse<String> submit = post(
                """
                {"query":"mutation($id: ID!) { submitInitiative(id: $id) { code status } }","variables":{"id":"%s"}}
                """
                        .formatted(LEDGER_ID),
                token);

        assertThat(submit.statusCode()).isEqualTo(200);
        assertThat(submit.body()).contains("FORBIDDEN");
        assertThat(submit.body()).containsAnyOf("\"code\":\"FORBIDDEN\"", "\"code\": \"FORBIDDEN\"");

        HttpResponse<String> after = post(
                """
                {"query":"query($id: ID!) { project(id: $id) { status } }","variables":{"id":"%s"}}
                """
                        .formatted(LEDGER_ID),
                token);
        assertThat(field(after.body(), STATUS_FIELD)).isEqualTo("DRAFT");
    }

    @Test
    void submitInitiativeOwnOwnerSucceeds() throws Exception {
        UUID owner = UUID.fromString(JWT_OWNER_ID);
        String token = TestJwt.roleToken(owner, "INITIATOR");

        HttpResponse<String> submit = post(
                """
                {"query":"mutation($id: ID!) { submitInitiative(id: $id) { code status } }","variables":{"id":"%s"}}
                """
                        .formatted(LEDGER_ID),
                token);

        assertThat(submit.statusCode()).isEqualTo(200);
        assertThat(submit.body()).doesNotContain("errors");
        assertThat(field(submit.body(), STATUS_FIELD)).isEqualTo("SUBMITTED");
    }

    @Test
    void submitInitiativeAdminMaySubmitForeignInitiative() throws Exception {
        UUID admin = UUID.fromString("00000000-0000-4000-8000-000000000777");
        String token = TestJwt.roleToken(admin, "ADMIN");

        HttpResponse<String> submit = post(
                """
                {"query":"mutation($id: ID!) { submitInitiative(id: $id) { code status } }","variables":{"id":"%s"}}
                """
                        .formatted(LEDGER_ID),
                token);

        assertThat(submit.statusCode()).isEqualTo(200);
        assertThat(submit.body()).doesNotContain("errors");
        assertThat(field(submit.body(), STATUS_FIELD)).isEqualTo("SUBMITTED");
    }

    private static String field(String body, Pattern pattern) {
        Matcher matcher = pattern.matcher(body);
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    private HttpResponse<String> post(String json, String bearer) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + "/graphql"))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + bearer)
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
        return CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
