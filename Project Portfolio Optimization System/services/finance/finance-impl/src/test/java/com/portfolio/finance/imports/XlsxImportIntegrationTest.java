package com.portfolio.finance.imports;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.portfolio.contracts.fts.FileMetadata;
import com.portfolio.finance.integration.DomainProjectLookup;
import com.portfolio.finance.integration.FtsFileClient;
import com.portfolio.finance.messaging.FinanceEventPublisher;
import com.portfolio.finance.support.TestJwt;
import com.portfolio.finance.support.XlsxSheets;
import com.jayway.jsonpath.JsonPath;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class XlsxImportIntegrationTest {

    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final String PROJECT_CODE = "PRJ-DEMO";
    private static final UUID PROJECT_ID = UUID.fromString("00000000-0000-4000-8000-000000000701");
    private static final UUID FILE_ID = UUID.fromString("00000000-0000-4000-8000-000000000801");
    private static final String SHA = "b".repeat(64);

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    @DynamicPropertySource
    static void datasourceProps(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private FtsFileClient files;

    @MockitoBean
    private DomainProjectLookup projectLookup;

    @MockitoBean
    private FinanceEventPublisher events;

    @BeforeEach
    void stubCollaborators() {
        when(files.upload(any(), any(), any(), any(), any())).thenReturn(FileMetadata.newBuilder()
                .setId(FILE_ID.toString())
                .setSha256(SHA)
                .setBucket("IMPORTS")
                .setOriginalName("flows.xlsx")
                .setContentType(XLSX)
                .setSize(1)
                .setOwnerId("owner")
                .build());
        when(projectLookup.resolveCodes(any())).thenAnswer(invocation -> {
            Collection<String> codes = invocation.getArgument(0);
            Map<String, UUID> found = new LinkedHashMap<>();
            for (String code : codes) {
                if (code != null && PROJECT_CODE.equalsIgnoreCase(code.trim())) {
                    found.put(code.trim().toUpperCase(Locale.ROOT), PROJECT_ID);
                }
            }
            return found;
        });
    }

    @Test
    void uploadsXlsxReadyForReviewWithoutPublishing() throws Exception {
        UUID userId = UUID.randomUUID();
        byte[] xlsx = XlsxSheets.sheet(new Object[][] {
            {"project_code", "period_index", "amount"},
            {PROJECT_CODE, 0, -100},
            {PROJECT_CODE, 1, 110}
        });

        String body = mockMvc.perform(multipart("/api/v1/finance/imports")
                        .file(xlsxFile("flows.xlsx", xlsx))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TestJwt.analystToken(userId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value(ImportStatus.READY_FOR_REVIEW))
                .andExpect(jsonPath("$.fileId").value(FILE_ID.toString()))
                .andExpect(jsonPath("$.sha256").value(SHA))
                .andExpect(jsonPath("$.rowCount").value(2))
                .andExpect(jsonPath("$.errorCount").value(0))
                .andExpect(jsonPath("$.errors").isEmpty())
                .andReturn()
                .getResponse()
                .getContentAsString();

        UUID sessionId = UUID.fromString(JsonPath.read(body, "$.id"));
        Number snapshots = jdbc.queryForObject(
                "SELECT count(*) FROM finance.financial_snapshots WHERE source_session_id = ?",
                Number.class,
                sessionId);
        assertThat(snapshots.longValue()).isZero();
        List<UUID> published = jdbc.query(
                "SELECT published_snapshot_id FROM finance.import_sessions WHERE id = ?",
                (rs, rowNum) -> rs.getObject("published_snapshot_id", UUID.class),
                sessionId);
        assertThat(published).containsExactly((UUID) null);
        ArgumentCaptor<byte[]> stored = ArgumentCaptor.forClass(byte[].class);
        verify(files).upload(eq("IMPORTS"), eq("flows.xlsx"), eq(XLSX), stored.capture(), eq(userId.toString()));
        assertThat(stored.getValue()).startsWith((byte) 'P', (byte) 'K');
        verify(events, never()).snapshotPublished(any());
        verify(events, never()).importFailed(any(), any(), any());
    }

    @Test
    void uploadsXlsxBadRowAsImportError() throws Exception {
        UUID userId = UUID.randomUUID();
        byte[] xlsx = XlsxSheets.sheet(new Object[][] {
            {"project_code", "period_index", "amount"},
            {PROJECT_CODE, 0, -100},
            {PROJECT_CODE, -1, 10}
        });

        mockMvc.perform(multipart("/api/v1/finance/imports")
                        .file(xlsxFile("bad.xlsx", xlsx))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TestJwt.analystToken(userId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value(ImportStatus.COMPLETED_WITH_ERRORS))
                .andExpect(jsonPath("$.rowCount").value(2))
                .andExpect(jsonPath("$.errorCount").value(1))
                .andExpect(jsonPath("$.errors[0].rowNo").value(3))
                .andExpect(jsonPath("$.errors[0].code").value("INVALID_PERIOD"))
                .andExpect(jsonPath("$.errors[0].message").value("period_index must be >= 0"));

        verify(events).importFailed(eq(userId), any(), eq("period_index must be >= 0"));
        verify(events, never()).snapshotPublished(any());
    }

    private static MockMultipartFile xlsxFile(String name, byte[] content) {
        return new MockMultipartFile("file", name, XLSX, content);
    }
}
