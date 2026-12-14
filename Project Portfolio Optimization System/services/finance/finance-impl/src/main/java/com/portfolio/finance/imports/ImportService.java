package com.portfolio.finance.imports;

import com.portfolio.common.security.context.SecuritySupport;
import com.portfolio.contracts.fts.FileContent;
import com.portfolio.contracts.fts.FileMetadata;
import com.portfolio.finance.api.dto.CashFlowResponse;
import com.portfolio.finance.api.dto.ImportErrorResponse;
import com.portfolio.finance.api.dto.ImportSessionResponse;
import com.portfolio.finance.api.dto.ProjectCashFlowResponse;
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
import com.portfolio.finance.parse.ParseResult;
import com.portfolio.finance.parse.ParsedCashFlow;
import com.portfolio.finance.parse.RowError;
import com.portfolio.finance.snapshot.CashFlowEntity;
import com.portfolio.finance.snapshot.CashFlowRepository;
import com.portfolio.finance.snapshot.FinancialSnapshotEntity;
import com.portfolio.finance.snapshot.FinancialSnapshotRepository;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class ImportService {

    private static final String IMPORTS_BUCKET = "IMPORTS";
    private static final String CSV_TYPE = "text/csv";
    private static final String CSV_ALT_TYPE = "application/csv";
    private static final String XLSX_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final Set<String> XLSX_EXTENSION_TYPES = Set.of(
            "", "application/octet-stream", "application/zip", "application/vnd.ms-excel");

    private final FtsFileClient files;
    private final ImportSessionRepository sessions;
    private final ImportErrorRepository importErrors;
    private final FinancialSnapshotRepository snapshots;
    private final CashFlowRepository cashFlows;
    private final SecuritySupport security;
    private final FinanceEventPublisher events;
    private final CashFlowCsvParser csvParser;
    private final CashFlowXlsxParser xlsxParser;
    private final NpvCalculator npv;
    private final DomainProjectLookup projectLookup;

    @Transactional(readOnly = true)
    public List<ImportSessionResponse> list() {
        List<ImportSessionEntity> found = sessions.findAllByOrderByCreatedAtDesc();
        return toSessions(found);
    }

    @Transactional(readOnly = true)
    public ImportSessionResponse get(UUID id) {
        ImportSessionEntity session = sessions
                .findById(id)
                .orElseThrow(() -> FinanceException.importNotFound(id));
        return toSessions(List.of(session)).getFirst();
    }

    @Transactional
    public ImportSessionResponse create(MultipartFile file, UUID budgetPeriodId) {
        UUID userId = security.requireUserId();
        byte[] bytes = read(file);
        if (bytes.length == 0) {
            throw FinanceException.emptyFile();
        }
        String contentType = contentType(file);
        if (!CSV_TYPE.equals(contentType) && !CSV_ALT_TYPE.equals(contentType) && !XLSX_TYPE.equals(contentType)) {
            throw FinanceException.unsupportedMedia(contentType);
        }
        String storedType = XLSX_TYPE.equals(contentType) ? XLSX_TYPE : CSV_TYPE;
        FileMetadata stored =
                files.upload(IMPORTS_BUCKET, fileName(file, contentType), storedType, bytes, userId.toString());
        ParseResult parsed = withResolvedProjects(parseStored(bytes, storedType));
        Instant now = Instant.now();
        ImportSessionEntity session = new ImportSessionEntity();
        session.setId(UUID.randomUUID());
        session.setFileId(UUID.fromString(stored.getId()));
        session.setSha256(stored.getSha256());
        session.setUploadedBy(userId);
        session.setBudgetPeriodId(budgetPeriodId);
        session.setCreatedAt(now);
        session.setUpdatedAt(now);
        session.setPublishedSnapshotId(null);
        List<ImportErrorEntity> storedErrors = new ArrayList<>();
        if (parsed.fatal() != null) {
            session.setStatus(ImportStatus.FAILED);
            session.setRowCount(0);
            session.setErrorCount(1);
            storedErrors.add(errorEntity(session.getId(), parsed.fatal()));
        } else {
            session.setRowCount(parsed.dataRowCount());
            session.setErrorCount(parsed.errors().size());
            session.setStatus(parsed.errors().isEmpty()
                    ? ImportStatus.READY_FOR_REVIEW
                    : ImportStatus.COMPLETED_WITH_ERRORS);
            for (RowError error : parsed.errors()) {
                storedErrors.add(errorEntity(session.getId(), error));
            }
        }
        sessions.save(session);
        if (!storedErrors.isEmpty()) {
            importErrors.saveAll(storedErrors);
        }
        if (!ImportStatus.READY_FOR_REVIEW.equals(session.getStatus())) {
            String message = failureMessage(parsed);
            UUID sessionId = session.getId();
            afterCommit(() -> events.importFailed(userId, sessionId, message));
        }
        return toResponse(session, storedErrors);
    }

    @Transactional
    public SnapshotResponse publish(UUID sessionId, PublishImportRequest request) {
        UUID userId = security.requireUserId();
        BigDecimal rate = normalizeRate(request.discountRate());
        ImportSessionEntity session = sessions
                .findForUpdate(sessionId)
                .orElseThrow(() -> FinanceException.importNotFound(sessionId));
        if (ImportStatus.PUBLISHED.equals(session.getStatus())) {
            return toSnapshot(loadPublished(session));
        }
        if (!ImportStatus.READY_FOR_REVIEW.equals(session.getStatus())) {
            throw FinanceException.notPublishable(session.getStatus());
        }
        FileContent content = downloadVerified(session);
        byte[] bytes = content.getContent().toByteArray();
        ParseResult parsed = withResolvedProjects(parseStored(bytes, content.getMetadata().getContentType()));
        if (parsed.failed() || parsed.rows().isEmpty() || !parsed.errors().isEmpty()) {
            throw FinanceException.notPublishable(session.getStatus());
        }
        Map<String, UUID> ids = projectLookup.resolveCodes(
                parsed.rows().stream().map(ParsedCashFlow::projectCode).toList());
        Instant now = Instant.now();
        FinancialSnapshotEntity snapshot = new FinancialSnapshotEntity();
        snapshot.setId(UUID.randomUUID());
        snapshot.setSourceSessionId(session.getId());
        snapshot.setFileId(session.getFileId());
        snapshot.setSha256(session.getSha256());
        snapshot.setPublishedBy(userId);
        snapshot.setPublishedAt(now);
        snapshot.setDiscountRate(rate);
        snapshot.setLabel(blankToNull(request.label()));
        snapshots.save(snapshot);
        List<CashFlowEntity> storedFlows = new ArrayList<>();
        for (ParsedCashFlow row : parsed.rows()) {
            UUID projectId = ids.get(DomainProjectLookup.normalize(row.projectCode()));
            if (projectId == null) {
                throw FinanceException.notPublishable(session.getStatus());
            }
            CashFlowEntity flow = new CashFlowEntity();
            flow.setId(UUID.randomUUID());
            flow.setSnapshotId(snapshot.getId());
            flow.setProjectId(projectId);
            flow.setPeriodIndex(row.periodIndex());
            flow.setAmount(row.amount());
            storedFlows.add(flow);
        }
        cashFlows.saveAll(storedFlows);
        session.setStatus(ImportStatus.PUBLISHED);
        session.setPublishedSnapshotId(snapshot.getId());
        session.setUpdatedAt(now);
        sessions.save(session);
        UUID snapshotId = snapshot.getId();
        UUID fileId = snapshot.getFileId();
        String sha256 = snapshot.getSha256();
        Instant publishedAt = snapshot.getPublishedAt();
        String label = snapshot.getLabel();
        afterCommit(() -> events.snapshotPublished(
                new FinancialSnapshotPublished(snapshotId, fileId, sha256, userId, publishedAt, label)));
        return toSnapshot(snapshot, storedFlows);
    }

    @Transactional(readOnly = true)
    public List<SnapshotResponse> listSnapshots() {
        List<FinancialSnapshotEntity> found = snapshots.findAllByOrderByPublishedAtDesc();
        return toSnapshots(found);
    }

    @Transactional(readOnly = true)
    public SnapshotResponse getSnapshot(UUID id) {
        FinancialSnapshotEntity snapshot = snapshots
                .findById(id)
                .orElseThrow(() -> FinanceException.snapshotNotFound(id));
        return toSnapshots(List.of(snapshot)).getFirst();
    }

    private FinancialSnapshotEntity loadPublished(ImportSessionEntity session) {
        if (session.getPublishedSnapshotId() == null) {
            throw FinanceException.snapshotNotFound(session.getId());
        }
        return snapshots
                .findById(session.getPublishedSnapshotId())
                .orElseThrow(() -> FinanceException.snapshotNotFound(session.getPublishedSnapshotId()));
    }

    private FileContent downloadVerified(ImportSessionEntity session) {
        FileContent content = files.download(session.getFileId().toString());
        String actual = content.getMetadata().getSha256();
        if (actual == null || !actual.equalsIgnoreCase(session.getSha256())) {
            throw FinanceException.fileMismatch();
        }
        return content;
    }

    private ParseResult parseStored(byte[] bytes, String contentType) {
        String type = normalizeType(contentType);
        if (XLSX_TYPE.equals(type) || (XLSX_EXTENSION_TYPES.contains(type) && looksLikeXlsx(bytes))) {
            return xlsxParser.parse(bytes);
        }
        return csvParser.parse(bytes);
    }

    private List<ImportSessionResponse> toSessions(List<ImportSessionEntity> found) {
        if (found.isEmpty()) {
            return List.of();
        }
        List<UUID> ids = found.stream().map(ImportSessionEntity::getId).toList();
        Map<UUID, List<ImportErrorEntity>> bySession = new LinkedHashMap<>();
        for (ImportErrorEntity error : importErrors.findBySessionIdInOrderByRowNoAsc(ids)) {
            bySession.computeIfAbsent(error.getSessionId(), ignored -> new ArrayList<>()).add(error);
        }
        return found.stream()
                .map(session -> toResponse(session, bySession.getOrDefault(session.getId(), List.of())))
                .toList();
    }

    private ImportSessionResponse toResponse(ImportSessionEntity session, List<ImportErrorEntity> errors) {
        List<ImportErrorResponse> body = errors.stream()
                .map(error -> new ImportErrorResponse(
                        error.getId(), error.getRowNo(), error.getColumnName(), error.getCode(), error.getMessage()))
                .toList();
        return new ImportSessionResponse(
                session.getId(),
                session.getFileId(),
                session.getSha256(),
                session.getStatus(),
                session.getUploadedBy(),
                session.getBudgetPeriodId(),
                session.getRowCount(),
                session.getErrorCount(),
                session.getPublishedSnapshotId(),
                session.getCreatedAt(),
                session.getUpdatedAt(),
                body);
    }

    private SnapshotResponse toSnapshot(FinancialSnapshotEntity snapshot) {
        List<CashFlowEntity> flows = cashFlows.findBySnapshotIdIn(List.of(snapshot.getId()));
        return toSnapshot(snapshot, flows);
    }

    private List<SnapshotResponse> toSnapshots(List<FinancialSnapshotEntity> found) {
        if (found.isEmpty()) {
            return List.of();
        }
        List<UUID> ids = found.stream().map(FinancialSnapshotEntity::getId).toList();
        Map<UUID, List<CashFlowEntity>> bySnapshot = new LinkedHashMap<>();
        for (CashFlowEntity flow : cashFlows.findBySnapshotIdIn(ids)) {
            bySnapshot.computeIfAbsent(flow.getSnapshotId(), ignored -> new ArrayList<>()).add(flow);
        }
        return found.stream()
                .map(snapshot -> toSnapshot(snapshot, bySnapshot.getOrDefault(snapshot.getId(), List.of())))
                .toList();
    }

    private SnapshotResponse toSnapshot(FinancialSnapshotEntity snapshot, List<CashFlowEntity> flows) {
        Map<UUID, List<CashFlowEntity>> byProject = new LinkedHashMap<>();
        for (CashFlowEntity flow : flows) {
            byProject.computeIfAbsent(flow.getProjectId(), ignored -> new ArrayList<>()).add(flow);
        }
        List<ProjectCashFlowResponse> projects = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO.setScale(4, RoundingMode.UNNECESSARY);
        for (Map.Entry<UUID, List<CashFlowEntity>> entry : byProject.entrySet()) {
            List<CashFlowEntity> projectFlows = entry.getValue().stream()
                    .sorted(Comparator.comparingInt(CashFlowEntity::getPeriodIndex))
                    .toList();
            List<NpvCalculator.CashFlowPoint> points = projectFlows.stream()
                    .map(flow -> new NpvCalculator.CashFlowPoint(flow.getPeriodIndex(), flow.getAmount()))
                    .toList();
            BigDecimal projectNpv = npv.npv(snapshot.getDiscountRate(), points);
            total = total.add(projectNpv);
            projects.add(new ProjectCashFlowResponse(
                    entry.getKey(),
                    projectNpv,
                    projectFlows.stream()
                            .map(flow -> new CashFlowResponse(flow.getPeriodIndex(), flow.getAmount()))
                            .toList()));
        }
        projects.sort(Comparator.comparing(ProjectCashFlowResponse::projectId));
        return new SnapshotResponse(
                snapshot.getId(),
                snapshot.getSourceSessionId(),
                snapshot.getFileId(),
                snapshot.getSha256(),
                snapshot.getPublishedBy(),
                snapshot.getPublishedAt(),
                snapshot.getDiscountRate(),
                snapshot.getLabel(),
                total,
                projects);
    }

    private ParseResult withResolvedProjects(ParseResult parsed) {
        if (parsed.fatal() != null || parsed.rows().isEmpty()) {
            return parsed;
        }
        Map<String, UUID> ids = projectLookup.resolveCodes(
                parsed.rows().stream().map(ParsedCashFlow::projectCode).toList());
        List<RowError> errors = new ArrayList<>(parsed.errors());
        List<ParsedCashFlow> kept = new ArrayList<>();
        for (ParsedCashFlow row : parsed.rows()) {
            if (ids.containsKey(DomainProjectLookup.normalize(row.projectCode()))) {
                kept.add(row);
            } else {
                errors.add(new RowError(
                        row.rowNo(),
                        "project_code",
                        "UNKNOWN_PROJECT_CODE",
                        "Unknown project code: " + row.projectCode()));
            }
        }
        return ParseResult.parsed(parsed.dataRowCount(), kept, errors);
    }

    private static ImportErrorEntity errorEntity(UUID sessionId, RowError error) {
        ImportErrorEntity entity = new ImportErrorEntity();
        entity.setId(UUID.randomUUID());
        entity.setSessionId(sessionId);
        entity.setRowNo(error.rowNo());
        entity.setColumnName(error.columnName());
        entity.setCode(error.code());
        entity.setMessage(error.message());
        return entity;
    }

    private static String failureMessage(ParseResult parsed) {
        if (parsed.fatal() != null) {
            return parsed.fatal().message();
        }
        if (parsed.errors().isEmpty()) {
            return "Импорт финансов не выполнен";
        }
        String first = parsed.errors().getFirst().message();
        int extra = parsed.errors().size() - 1;
        return extra > 0 ? first + " (+" + extra + ")" : first;
    }

    private static BigDecimal normalizeRate(BigDecimal rate) {
        if (rate.compareTo(BigDecimal.ONE.negate()) <= 0) {
            throw FinanceException.invalidDiscountRate();
        }
        BigDecimal normalized = rate.stripTrailingZeros();
        if (normalized.scale() < 0) {
            normalized = normalized.setScale(0);
        }
        if (normalized.scale() > 6) {
            throw FinanceException.invalidDiscountRate();
        }
        return normalized.setScale(6);
    }

    private static byte[] read(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException ex) {
            throw FinanceException.uploadReadFailed();
        }
    }

    private static String contentType(MultipartFile file) {
        String normalized = normalizeType(file.getContentType());
        if (XLSX_TYPE.equals(normalized)) {
            return XLSX_TYPE;
        }
        if (XLSX_EXTENSION_TYPES.contains(normalized) && hasExtension(file, ".xlsx")) {
            return XLSX_TYPE;
        }
        if (normalized.isEmpty() && hasExtension(file, ".csv")) {
            return CSV_TYPE;
        }
        return normalized;
    }

    private static String normalizeType(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String type = raw.toLowerCase(Locale.ROOT).trim();
        int separator = type.indexOf(';');
        if (separator >= 0) {
            type = type.substring(0, separator).trim();
        }
        return type;
    }

    private static boolean hasExtension(MultipartFile file, String extension) {
        return baseName(file).toLowerCase(Locale.ROOT).endsWith(extension);
    }

    private static String baseName(MultipartFile file) {
        String name = file.getOriginalFilename();
        if (name == null || name.isBlank()) {
            return "";
        }
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        String base = slash >= 0 ? name.substring(slash + 1) : name;
        return base.strip();
    }

    private static String fileName(MultipartFile file, String contentType) {
        String base = baseName(file);
        if (base.isEmpty()) {
            return XLSX_TYPE.equals(contentType) ? "import.xlsx" : "import.csv";
        }
        return base;
    }

    private static boolean looksLikeXlsx(byte[] bytes) {
        return bytes.length >= 4
                && bytes[0] == 'P'
                && bytes[1] == 'K'
                && (bytes[2] & 0xFF) == 0x03
                && (bytes[3] & 0xFF) == 0x04;
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.strip();
    }

    private static void afterCommit(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            action.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }
}
