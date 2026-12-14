package com.portfolio.domain.portfolio.service.impl;

import com.portfolio.contracts.fts.FileMetadata;
import com.portfolio.domain.api.portfolio.dto.PortfolioReportResponse;
import com.portfolio.domain.integration.FileClient;
import com.portfolio.domain.portfolio.entity.OptimizationRunEntity;
import com.portfolio.domain.portfolio.entity.ReportEntity;
import com.portfolio.domain.portfolio.entity.RunItemEntity;
import com.portfolio.domain.portfolio.repository.OptimizationRunRepository;
import com.portfolio.domain.portfolio.repository.ReportRepository;
import com.portfolio.domain.portfolio.repository.RunItemRepository;
import com.portfolio.domain.portfolio.service.ReportService;
import com.portfolio.domain.portfolio.support.PortfolioAudit;
import com.portfolio.domain.portfolio.support.PortfolioExceptions;
import com.portfolio.domain.portfolio.support.ReportComposer;
import com.portfolio.domain.portfolio.support.ReportComposer.ComposedReport;
import com.portfolio.domain.portfolio.support.SnapshotCodec;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ReportServiceImpl implements ReportService {

    private static final Set<String> REPORTABLE = Set.of("OPTIMAL", "FEASIBLE");
    private static final String REPORT_TYPE = "PORTFOLIO_DECISION";

    private final ReportRepository reports;
    private final OptimizationRunRepository runs;
    private final RunItemRepository runItems;
    private final FileClient files;
    private final PortfolioAudit audit;

    @Override
    @Transactional(readOnly = true)
    public List<PortfolioReportResponse> list(UUID scenarioId, UUID runId) {
        List<ReportEntity> rows;
        if (runId != null) {
            rows = reports.findByRunIdOrderByGeneratedAtDesc(runId);
        } else if (scenarioId != null) {
            rows = reports.findByScenarioIdOrderByGeneratedAtDesc(scenarioId);
        } else {
            rows = reports.findAllByOrderByGeneratedAtDesc();
        }
        List<PortfolioReportResponse> result = new ArrayList<>();
        for (ReportEntity row : rows) {
            result.add(toResponse(row));
        }
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public PortfolioReportResponse get(UUID id) {
        return toResponse(reports.findById(id).orElseThrow(() -> PortfolioExceptions.notFound("Report not found")));
    }

    @Override
    @Transactional
    public PortfolioReportResponse generate(UUID runId, UUID actorId) {
        OptimizationRunEntity run = runs.findById(runId)
                .orElseThrow(() -> PortfolioExceptions.notFound("Optimization run not found"));
        if ("STALE".equals(run.getStatus())) {
            throw PortfolioExceptions.conflict("STALE_RUN", "Stale runs cannot be reported");
        }
        if (!REPORTABLE.contains(run.getStatus())) {
            throw PortfolioExceptions.conflict("REPORT_NOT_AVAILABLE", "A report needs a completed optimal run");
        }
        List<RunItemEntity> items = runItems.findByIdRunIdOrderByIdProjectIdAsc(run.getId());
        ComposedReport composed = ReportComposer.compose(
                run.getInputSnapshot(), items, run.getBudgetUsed(), run.getObjectiveValue());
        Map<String, Object> document = ReportComposer.document(run.getScenarioId(), run.getId(), composed);
        byte[] body = SnapshotCodec.canonical(document).getBytes(StandardCharsets.UTF_8);
        String sha = SnapshotCodec.sha256(SnapshotCodec.canonical(document));
        FileMetadata stored = files.upload(
                "REPORTS",
                "portfolio-report-" + run.getId() + ".json",
                "application/json",
                body,
                actorId.toString());
        UUID fileId;
        try {
            fileId = UUID.fromString(stored.getId());
        } catch (IllegalArgumentException ex) {
            throw PortfolioExceptions.badGateway("FTS_RESPONSE_INVALID", "File storage did not return a file id");
        }
        ReportEntity report = new ReportEntity();
        report.setRunId(run.getId());
        report.setScenarioId(run.getScenarioId());
        report.setReportType(REPORT_TYPE);
        report.setFileId(fileId);
        report.setSha256(sha);
        report.setGeneratedBy(actorId);
        reports.save(report);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("runId", run.getId().toString());
        payload.put("fileId", fileId.toString());
        payload.put("sha256", sha);
        audit.success(actorId, "REPORT_GENERATED", "REPORT", report.getId(), payload);
        return toResponse(report, composed);
    }

    private PortfolioReportResponse toResponse(ReportEntity report) {
        OptimizationRunEntity run = runs.findById(report.getRunId()).orElse(null);
        if (run == null) {
            return toResponse(report, new ComposedReport(null, null, null, List.of(), List.of(), List.of()));
        }
        ComposedReport composed = ReportComposer.compose(
                run.getInputSnapshot(),
                runItems.findByIdRunIdOrderByIdProjectIdAsc(run.getId()),
                run.getBudgetUsed(),
                run.getObjectiveValue());
        return toResponse(report, composed);
    }

    private static PortfolioReportResponse toResponse(ReportEntity report, ComposedReport composed) {
        return new PortfolioReportResponse(
                report.getId(),
                report.getRunId(),
                report.getScenarioId(),
                report.getReportType(),
                report.getFileId(),
                report.getSha256(),
                report.getGeneratedBy(),
                report.getGeneratedAt(),
                composed.totalBudget(),
                composed.budgetUsed(),
                composed.objectiveValue(),
                composed.composition(),
                composed.excluded(),
                composed.byDepartment());
    }
}
