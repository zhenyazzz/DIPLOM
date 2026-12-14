package com.portfolio.finance.imports;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.protobuf.ByteString;
import com.portfolio.common.security.context.SecuritySupport;
import com.portfolio.contracts.fts.FileContent;
import com.portfolio.contracts.fts.FileMetadata;
import com.portfolio.finance.api.dto.ImportSessionResponse;
import com.portfolio.finance.api.dto.PublishImportRequest;
import com.portfolio.finance.api.dto.SnapshotResponse;
import com.portfolio.finance.error.FinanceException;
import com.portfolio.finance.integration.DomainProjectLookup;
import com.portfolio.finance.integration.FtsFileClient;
import com.portfolio.finance.messaging.FinanceEventPublisher;
import com.portfolio.finance.messaging.FinancialSnapshotPublished;
import com.portfolio.finance.npv.NpvCalculator;
import com.portfolio.finance.parse.CashFlowCsvParser;
import com.portfolio.finance.parse.CashFlowXlsxParser;
import com.portfolio.finance.support.XlsxSheets;
import com.portfolio.finance.snapshot.CashFlowEntity;
import com.portfolio.finance.snapshot.CashFlowRepository;
import com.portfolio.finance.snapshot.FinancialSnapshotEntity;
import com.portfolio.finance.snapshot.FinancialSnapshotRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

@ExtendWith(MockitoExtension.class)
class ImportServiceTest {

    private static final UUID USER = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final UUID PROJECT = UUID.fromString("00000000-0000-4000-8000-000000000701");
    private static final String PROJECT_CODE = "PRJ-DEMO";
    private static final UUID FILE = UUID.fromString("00000000-0000-4000-8000-000000000801");
    private static final String SHA = "a".repeat(64);

    @Mock
    private FtsFileClient files;

    @Mock
    private ImportSessionRepository sessions;

    @Mock
    private ImportErrorRepository importErrors;

    @Mock
    private FinancialSnapshotRepository snapshots;

    @Mock
    private CashFlowRepository cashFlows;

    @Mock
    private SecuritySupport security;

    @Mock
    private FinanceEventPublisher events;

    @Mock
    private DomainProjectLookup projectLookup;

    private ImportService service;

    @BeforeEach
    void setUp() {
        service = new ImportService(
                files,
                sessions,
                importErrors,
                snapshots,
                cashFlows,
                security,
                events,
                new CashFlowCsvParser(),
                new CashFlowXlsxParser(),
                new NpvCalculator(),
                projectLookup);
        lenient().when(projectLookup.resolveCodes(any())).thenReturn(Map.of(PROJECT_CODE, PROJECT));
    }

    @Test
    void createStoresCsvInFtsAndLeavesAReviewableSession() {
        when(security.requireUserId()).thenReturn(USER);
        when(files.upload(any(), any(), any(), any(), any())).thenReturn(storedFile());
        when(sessions.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        byte[] csv = csv("-100", "110");

        ImportSessionResponse response =
                service.create(new MockMultipartFile("file", "flows.csv", "text/csv", csv), null);

        assertThat(response.status()).isEqualTo(ImportStatus.READY_FOR_REVIEW);
        assertThat(response.fileId()).isEqualTo(FILE);
        assertThat(response.sha256()).isEqualTo(SHA);
        assertThat(response.rowCount()).isEqualTo(2);
        assertThat(response.errorCount()).isZero();
        verify(events, never()).importFailed(any(), any(), any());
    }

    @Test
    void createStoresXlsxInFtsWithoutPublishing() {
        when(security.requireUserId()).thenReturn(USER);
        when(files.upload(any(), any(), any(), any(), any())).thenReturn(storedFile());
        when(sessions.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        byte[] xlsx = XlsxSheets.sheet(new Object[][] {
            {"project_code", "period_index", "amount"},
            {PROJECT_CODE, 0, -100},
            {PROJECT_CODE, 1, 110}
        });

        ImportSessionResponse response = service.create(
                new MockMultipartFile(
                        "file",
                        "flows.xlsx",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                        xlsx),
                null);

        assertThat(response.status()).isEqualTo(ImportStatus.READY_FOR_REVIEW);
        assertThat(response.publishedSnapshotId()).isNull();
        assertThat(response.rowCount()).isEqualTo(2);
        assertThat(response.errorCount()).isZero();
        verify(files)
                .upload(
                        eq("IMPORTS"),
                        eq("flows.xlsx"),
                        eq("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
                        any(),
                        eq(USER.toString()));
        verify(snapshots, never()).save(any());
        verify(events, never()).snapshotPublished(any());
    }

    @Test
    void createAcceptsXlsxExtensionWhenContentTypeIsGeneric() {
        when(security.requireUserId()).thenReturn(USER);
        when(files.upload(any(), any(), any(), any(), any())).thenReturn(storedFile());
        when(sessions.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        byte[] xlsx = XlsxSheets.sheet(new Object[][] {
            {"period_index", "amount", "project_code"},
            {0, "-100.50", PROJECT_CODE}
        });

        ImportSessionResponse response = service.create(
                new MockMultipartFile("file", "C:\\in\\flows.XLSX", "application/octet-stream", xlsx), null);

        assertThat(response.status()).isEqualTo(ImportStatus.READY_FOR_REVIEW);
        assertThat(response.rowCount()).isEqualTo(1);
        assertThat(response.errors()).isEmpty();
        verify(files)
                .upload(
                        eq("IMPORTS"),
                        eq("flows.XLSX"),
                        eq("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
                        any(),
                        eq(USER.toString()));
    }

    @Test
    void createRejectsNonSpreadsheetContentType() {
        when(security.requireUserId()).thenReturn(USER);

        assertThatThrownBy(() -> service.create(
                        new MockMultipartFile("file", "flows.xlsx", "image/png", new byte[] {'P', 'K', 3, 4}), null))
                .isInstanceOf(FinanceException.class)
                .extracting("status", "code")
                .containsExactly(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "CONTENT_TYPE_NOT_ALLOWED");
        verify(files, never()).upload(any(), any(), any(), any(), any());
    }

    @Test
    void createWithRowErrorsNotifiesImportFailed() {
        when(security.requireUserId()).thenReturn(USER);
        when(files.upload(any(), any(), any(), any(), any())).thenReturn(storedFile());
        when(sessions.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(importErrors.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(projectLookup.resolveCodes(any())).thenReturn(Map.of());
        byte[] csv = ("project_code,period_index,amount\nUNKNOWN-CODE,0,10\n").getBytes(StandardCharsets.UTF_8);

        ImportSessionResponse response =
                service.create(new MockMultipartFile("file", "flows.csv", "text/csv", csv), null);

        assertThat(response.status()).isEqualTo(ImportStatus.COMPLETED_WITH_ERRORS);
        assertThat(response.errors()).extracting("code").containsExactly("UNKNOWN_PROJECT_CODE");
        verify(events).importFailed(USER, response.id(), "Unknown project code: UNKNOWN-CODE");
    }

    @Test
    void publishWritesCashFlowsComputesNpvAndEmitsSnapshot() {
        when(security.requireUserId()).thenReturn(USER);
        ImportSessionEntity session = readySession();
        when(sessions.findForUpdate(session.getId())).thenReturn(Optional.of(session));
        when(files.download(FILE.toString())).thenReturn(content(csv("-100", "110")));
        when(snapshots.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(cashFlows.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        SnapshotResponse response = service.publish(session.getId(), new PublishImportRequest(new BigDecimal("0.10"), " 2026 "));

        assertThat(session.getStatus()).isEqualTo(ImportStatus.PUBLISHED);
        assertThat(session.getPublishedSnapshotId()).isEqualTo(response.id());
        assertThat(response.npv()).isEqualByComparingTo("0.0000");
        assertThat(response.label()).isEqualTo("2026");
        assertThat(response.discountRate()).isEqualByComparingTo("0.100000");
        assertThat(response.projects()).hasSize(1);
        ArgumentCaptor<FinancialSnapshotPublished> published = ArgumentCaptor.forClass(FinancialSnapshotPublished.class);
        verify(events).snapshotPublished(published.capture());
        assertThat(published.getValue().id()).isEqualTo(response.id());
        assertThat(published.getValue().sha256()).isEqualTo(SHA);
    }

    @Test
    void publishXlsxWritesImmutableSnapshot() {
        when(security.requireUserId()).thenReturn(USER);
        ImportSessionEntity session = readySession();
        when(sessions.findForUpdate(session.getId())).thenReturn(Optional.of(session));
        byte[] xlsx = XlsxSheets.sheet(new Object[][] {
            {"project_code", "period_index", "amount"},
            {PROJECT_CODE, 0, -100},
            {PROJECT_CODE, 1, 110}
        });
        when(files.download(FILE.toString()))
                .thenReturn(content(xlsx, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "flows.xlsx"));
        when(snapshots.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(cashFlows.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        SnapshotResponse response = service.publish(session.getId(), new PublishImportRequest(new BigDecimal("0.10"), "xlsx"));

        assertThat(session.getStatus()).isEqualTo(ImportStatus.PUBLISHED);
        assertThat(session.getPublishedSnapshotId()).isEqualTo(response.id());
        assertThat(response.npv()).isEqualByComparingTo("0.0000");
        assertThat(response.projects()).hasSize(1);
        verify(events).snapshotPublished(any());
    }

    @Test
    void publishTwiceReturnsTheSameSnapshot() {
        when(security.requireUserId()).thenReturn(USER);
        ImportSessionEntity session = readySession();
        session.setStatus(ImportStatus.PUBLISHED);
        UUID snapshotId = UUID.randomUUID();
        session.setPublishedSnapshotId(snapshotId);
        FinancialSnapshotEntity snapshot = new FinancialSnapshotEntity();
        snapshot.setId(snapshotId);
        snapshot.setSourceSessionId(session.getId());
        snapshot.setFileId(FILE);
        snapshot.setSha256(SHA);
        snapshot.setPublishedBy(USER);
        snapshot.setPublishedAt(session.getCreatedAt());
        snapshot.setDiscountRate(new BigDecimal("0.100000"));
        CashFlowEntity flow = new CashFlowEntity();
        flow.setId(UUID.randomUUID());
        flow.setSnapshotId(snapshotId);
        flow.setProjectId(PROJECT);
        flow.setPeriodIndex(0);
        flow.setAmount(new BigDecimal("-100.0000"));
        when(sessions.findForUpdate(session.getId())).thenReturn(Optional.of(session));
        when(snapshots.findById(snapshotId)).thenReturn(Optional.of(snapshot));
        when(cashFlows.findBySnapshotIdIn(List.of(snapshotId))).thenReturn(List.of(flow));

        SnapshotResponse response = service.publish(session.getId(), new PublishImportRequest(new BigDecimal("0.20"), "other"));

        assertThat(response.id()).isEqualTo(snapshotId);
        assertThat(response.discountRate()).isEqualByComparingTo("0.100000");
        verify(files, never()).download(any());
        verify(snapshots, never()).save(any());
        verify(events, never()).snapshotPublished(any());
    }

    @Test
    void publishRejectsASessionWithErrors() {
        when(security.requireUserId()).thenReturn(USER);
        ImportSessionEntity session = readySession();
        session.setStatus(ImportStatus.COMPLETED_WITH_ERRORS);
        when(sessions.findForUpdate(session.getId())).thenReturn(Optional.of(session));

        assertThatThrownBy(() -> service.publish(session.getId(), new PublishImportRequest(new BigDecimal("0.10"), null)))
                .isInstanceOf(FinanceException.class)
                .extracting("status", "code")
                .containsExactly(HttpStatus.CONFLICT, "IMPORT_NOT_PUBLISHABLE");
    }

    private static FileMetadata storedFile() {
        return FileMetadata.newBuilder()
                .setId(FILE.toString())
                .setSha256(SHA)
                .setBucket("IMPORTS")
                .setOriginalName("flows.csv")
                .setContentType("text/csv")
                .setSize(1)
                .setOwnerId(USER.toString())
                .build();
    }

    private static FileContent content(byte[] bytes) {
        return content(bytes, "text/csv", "flows.csv");
    }

    private static FileContent content(byte[] bytes, String contentType, String name) {
        return FileContent.newBuilder()
                .setMetadata(FileMetadata.newBuilder()
                        .setId(FILE.toString())
                        .setSha256(SHA)
                        .setBucket("IMPORTS")
                        .setOriginalName(name)
                        .setContentType(contentType)
                        .setSize(bytes.length)
                        .setOwnerId(USER.toString())
                        .build())
                .setContent(ByteString.copyFrom(bytes))
                .build();
    }

    private static byte[] csv(String first, String second) {
        return """
                project_code,period_index,amount
                %s,0,%s
                %s,1,%s
                """.formatted(PROJECT_CODE, first, PROJECT_CODE, second).getBytes(StandardCharsets.UTF_8);
    }

    private static ImportSessionEntity readySession() {
        ImportSessionEntity session = new ImportSessionEntity();
        session.setId(UUID.randomUUID());
        session.setFileId(FILE);
        session.setSha256(SHA);
        session.setStatus(ImportStatus.READY_FOR_REVIEW);
        session.setUploadedBy(USER);
        session.setRowCount(2);
        session.setErrorCount(0);
        session.setCreatedAt(java.time.Instant.parse("2026-11-29T12:00:00Z"));
        session.setUpdatedAt(session.getCreatedAt());
        return session;
    }
}
