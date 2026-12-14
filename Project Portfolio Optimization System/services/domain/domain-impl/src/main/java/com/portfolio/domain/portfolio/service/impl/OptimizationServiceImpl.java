package com.portfolio.domain.portfolio.service.impl;

import tools.jackson.databind.JsonNode;
import com.portfolio.contracts.calc.OptimizeBinaryRequest;
import com.portfolio.contracts.calc.OptimizeBinaryResponse;
import com.portfolio.domain.api.portfolio.dto.OptimizationRunResponse;
import com.portfolio.domain.api.portfolio.dto.ReadinessResponse;
import com.portfolio.domain.api.portfolio.dto.RunAcceptedResponse;
import com.portfolio.domain.api.portfolio.dto.RunItemResponse;
import com.portfolio.domain.error.DomainException;
import com.portfolio.domain.integration.CalcClient;
import com.portfolio.domain.portfolio.entity.OptimizationRunEntity;
import com.portfolio.domain.portfolio.entity.RunItemEntity;
import com.portfolio.domain.portfolio.entity.RunItemId;
import com.portfolio.domain.portfolio.entity.ScenarioEntity;
import com.portfolio.domain.portfolio.repository.OptimizationRunRepository;
import com.portfolio.domain.portfolio.repository.RunItemRepository;
import com.portfolio.domain.portfolio.repository.ScenarioRepository;
import com.portfolio.domain.portfolio.service.OptimizationService;
import com.portfolio.domain.portfolio.service.PortfolioNotifier;
import com.portfolio.domain.portfolio.service.RunQueuedEvent;
import com.portfolio.domain.portfolio.service.ScenarioWorkspace;
import com.portfolio.domain.portfolio.service.ScenarioWorkspace.Loaded;
import com.portfolio.domain.portfolio.support.PortfolioAudit;
import com.portfolio.domain.portfolio.support.PortfolioExceptions;
import com.portfolio.domain.portfolio.support.PortfolioMoney;
import com.portfolio.domain.portfolio.support.RunSnapshots;
import com.portfolio.domain.portfolio.support.RunVerifier;
import com.portfolio.domain.portfolio.support.RunVerifier.Verification;
import com.portfolio.domain.portfolio.support.SnapshotCodec;
import com.portfolio.domain.portfolio.support.SnapshotRequests;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@RequiredArgsConstructor
public class OptimizationServiceImpl implements OptimizationService {

    private static final String OPTIMIZING = "OPTIMIZING";
    private static final String RUNNING = "RUNNING";
    private static final String QUEUED = "QUEUED";

    private final ScenarioRepository scenarios;
    private final OptimizationRunRepository runs;
    private final RunItemRepository runItems;
    private final ScenarioWorkspace workspace;
    private final CalcClient calc;
    private final PlatformTransactionManager transactionManager;
    private final ApplicationEventPublisher events;
    private final PortfolioAudit audit;
    private final PortfolioNotifier notifier;

    @Override
    @Transactional
    public RunAcceptedResponse enqueue(UUID scenarioId, UUID actorId) {
        ScenarioEntity scenario = scenarios.findLockedById(scenarioId)
                .orElseThrow(() -> PortfolioExceptions.notFound("Scenario not found"));
        if ("APPROVED".equals(scenario.getStatus()) || "ARCHIVED".equals(scenario.getStatus())) {
            throw PortfolioExceptions.conflict("SCENARIO_LOCKED", "Approved or archived scenarios cannot be optimized");
        }
        workspace.refreshSnapshot(scenario);
        Loaded loaded = workspace.load(scenario);
        ReadinessResponse readiness = workspace.readiness(loaded);
        if (!readiness.ready()) {
            String message = readiness.issues().stream()
                    .map(issue -> issue.code() + ": " + issue.message())
                    .collect(Collectors.joining("; "));
            throw PortfolioExceptions.conflict("NOT_READY", message);
        }
        if (loaded.model() == null) {
            throw PortfolioExceptions.badRequest("MODEL_NOT_FOUND", "Scoring model was not found");
        }
        Map<String, Object> snapshot = RunSnapshots.build(
                scenario,
                loaded.model(),
                loaded.weights(),
                loaded.items(),
                loaded.projects(),
                loaded.scores(),
                loaded.links());
        String canonical = SnapshotCodec.canonical(snapshot);
        Map<String, Object> parameters = new TreeMap<>();
        if (scenario.getMaxProjects() != null) {
            parameters.put("maxProjects", scenario.getMaxProjects());
        }
        OptimizationRunEntity run = new OptimizationRunEntity();
        run.setScenarioId(scenario.getId());
        run.setScenarioVersion(scenario.getVersion() == null ? 1L : scenario.getVersion());
        run.setStatus(QUEUED);
        run.setAlgorithmCode(RunSnapshots.ALGORITHM);
        run.setAlgorithmVersion(RunSnapshots.ALGORITHM_VERSION);
        run.setParameters(SnapshotCodec.tree(parameters));
        run.setInputSnapshot(SnapshotCodec.tree(snapshot));
        run.setInputSha256(SnapshotCodec.sha256(canonical));
        run.setRequestedBy(actorId);
        runs.save(run);
        scenario.setStatus(OPTIMIZING);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("scenarioId", scenario.getId().toString());
        payload.put("inputSha256", run.getInputSha256());
        audit.success(actorId, "RUN_QUEUED", "OPTIMIZATION_RUN", run.getId(), payload);
        events.publishEvent(new RunQueuedEvent(run.getId()));
        return new RunAcceptedResponse(run.getId(), scenario.getId(), run.getStatus());
    }

    @Override
    @Transactional(readOnly = true)
    public OptimizationRunResponse get(UUID id) {
        OptimizationRunEntity run = runs.findById(id)
                .orElseThrow(() -> PortfolioExceptions.notFound("Optimization run not found"));
        return toResponse(run, runItems.findByIdRunIdOrderByIdProjectIdAsc(run.getId()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<OptimizationRunResponse> listByScenario(UUID scenarioId) {
        if (!scenarios.existsById(scenarioId)) {
            throw PortfolioExceptions.notFound("Scenario not found");
        }
        List<OptimizationRunResponse> result = new ArrayList<>();
        for (OptimizationRunEntity run : runs.findByScenarioIdOrderByQueuedAtDesc(scenarioId)) {
            result.add(toResponse(run, runItems.findByIdRunIdOrderByIdProjectIdAsc(run.getId())));
        }
        return result;
    }

    @Override
    public void execute(UUID runId) {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        OptimizeBinaryRequest request = tx.execute(status -> markRunning(runId));
        if (request == null) {
            return;
        }
        OptimizeBinaryResponse response;
        try {
            response = calc.optimize(request);
        } catch (RuntimeException ex) {
            tx.executeWithoutResult(status -> fail(runId, failureCode(ex), ex.getMessage()));
            return;
        }
        try {
            tx.executeWithoutResult(status -> complete(runId, response));
        } catch (RuntimeException ex) {
            tx.executeWithoutResult(status -> fail(runId, "RUN_FAILED", ex.getMessage()));
        }
    }

    private OptimizeBinaryRequest markRunning(UUID runId) {
        OptimizationRunEntity run = runs.findById(runId).orElse(null);
        if (run == null || !QUEUED.equals(run.getStatus())) {
            return null;
        }
        scenarios.findLockedById(run.getScenarioId()).orElse(null);
        run = runs.findById(runId).orElse(null);
        if (run == null || !QUEUED.equals(run.getStatus())) {
            return null;
        }
        try {
            OptimizeBinaryRequest request = SnapshotRequests.toCalc(run.getInputSnapshot());
            run.setStatus(RUNNING);
            run.setStartedAt(Instant.now());
            return request;
        } catch (RuntimeException ex) {
            failLocked(run, "SNAPSHOT_INVALID", ex.getMessage());
            return null;
        }
    }

    private void complete(UUID runId, OptimizeBinaryResponse response) {
        OptimizationRunEntity run = runs.findById(runId).orElse(null);
        if (run == null || !RUNNING.equals(run.getStatus())) {
            return;
        }
        ScenarioEntity scenario = scenarios.findLockedById(run.getScenarioId()).orElse(null);
        run = runs.findById(runId).orElse(null);
        if (run == null || !RUNNING.equals(run.getStatus())) {
            return;
        }
        JsonNode snapshot = run.getInputSnapshot();
        Verification verification = RunVerifier.verify(
                SnapshotRequests.budget(snapshot),
                SnapshotRequests.maxProjects(snapshot),
                SnapshotRequests.candidates(snapshot),
                SnapshotRequests.links(snapshot),
                response.getStatus(),
                response.getSelectedIdsList(),
                decimal(response.getBudgetUsed()));
        run.setStatus(verification.runStatus());
        run.setErrorCode(verification.errorCode());
        run.setErrorMessage(verification.errorMessage());
        run.setBudgetUsed(verification.budgetUsed());
        run.setObjectiveValue(objective(response.getObjective()));
        Instant finished = Instant.now();
        run.setFinishedAt(finished);
        run.setExecutionSeconds(seconds(run.getStartedAt(), finished));
        runItems.deleteByRunId(run.getId());
        for (RunVerifier.ItemOutcome outcome : verification.items()) {
            RunItemEntity item = new RunItemEntity();
            item.setId(new RunItemId(run.getId(), outcome.projectId()));
            item.setSelected(outcome.selected());
            item.setScore(outcome.score());
            item.setCost(outcome.cost());
            item.setSelectionReason(outcome.reason());
            runItems.save(item);
        }
        boolean success = "OPTIMAL".equals(verification.runStatus()) || "FEASIBLE".equals(verification.runStatus());
        applyScenarioStatus(scenario, success);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("status", verification.runStatus());
        if (verification.errorCode() != null) {
            payload.put("errorCode", verification.errorCode());
        }
        audit.success(run.getRequestedBy(), success ? "RUN_COMPLETED" : "RUN_FAILED", "OPTIMIZATION_RUN", run.getId(), payload);
        if (scenario != null) {
            notifier.runFinished(scenario.getCreatedBy(), run.getId(), scenario.getCode(), success);
        }
    }

    private void fail(UUID runId, String code, String message) {
        OptimizationRunEntity run = runs.findById(runId).orElse(null);
        if (run == null || (!RUNNING.equals(run.getStatus()) && !QUEUED.equals(run.getStatus()))) {
            return;
        }
        scenarios.findLockedById(run.getScenarioId()).orElse(null);
        run = runs.findById(runId).orElse(null);
        if (run == null || (!RUNNING.equals(run.getStatus()) && !QUEUED.equals(run.getStatus()))) {
            return;
        }
        failLocked(run, code, message);
    }

    private void failLocked(OptimizationRunEntity run, String code, String message) {
        ScenarioEntity scenario = scenarios.findById(run.getScenarioId()).orElse(null);
        run.setStatus("FAILED");
        run.setErrorCode(limit(code, 80));
        run.setErrorMessage(message == null || message.isBlank() ? "Optimization failed" : message);
        Instant finished = Instant.now();
        run.setFinishedAt(finished);
        run.setExecutionSeconds(seconds(run.getStartedAt(), finished));
        applyScenarioStatus(scenario, false);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("errorCode", run.getErrorCode());
        audit.success(run.getRequestedBy(), "RUN_FAILED", "OPTIMIZATION_RUN", run.getId(), payload);
        if (scenario != null) {
            notifier.runFinished(scenario.getCreatedBy(), run.getId(), scenario.getCode(), false);
        }
    }

    private static void applyScenarioStatus(ScenarioEntity scenario, boolean success) {
        if (scenario == null || !"OPTIMIZING".equals(scenario.getStatus())) {
            return;
        }
        scenario.setStatus(success ? "OPTIMIZED" : "READY_FOR_OPTIMIZATION");
    }

    private static String failureCode(RuntimeException ex) {
        if (ex instanceof DomainException domain) {
            return domain.getCode();
        }
        return "CALC_FAILED";
    }

    private static BigDecimal decimal(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(raw.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static BigDecimal objective(String raw) {
        BigDecimal value = decimal(raw);
        if (value == null) {
            return null;
        }
        if (value.scale() > 8) {
            return value.setScale(8, RoundingMode.HALF_UP);
        }
        return value;
    }

    private static BigDecimal seconds(Instant started, Instant finished) {
        if (started == null || finished == null) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.UNNECESSARY);
        }
        long nanos = Math.max(0L, Duration.between(started, finished).toNanos());
        return BigDecimal.valueOf(nanos).divide(new BigDecimal("1000000000"), 4, RoundingMode.HALF_UP);
    }

    private static String limit(String value, int max) {
        if (value == null || value.isBlank()) {
            return "RUN_FAILED";
        }
        String trimmed = value.trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }

    private static OptimizationRunResponse toResponse(OptimizationRunEntity run, List<RunItemEntity> items) {
        List<RunItemResponse> rows = new ArrayList<>();
        for (RunItemEntity item : items) {
            rows.add(new RunItemResponse(
                    item.getId().getProjectId(),
                    item.isSelected(),
                    item.getScore(),
                    item.getCost(),
                    item.getSelectionReason()));
        }
        return new OptimizationRunResponse(
                run.getId(),
                run.getScenarioId(),
                run.getScenarioVersion(),
                run.getStatus(),
                run.getAlgorithmCode(),
                run.getAlgorithmVersion(),
                run.getObjectiveValue(),
                run.getBudgetUsed(),
                run.getInputSha256(),
                run.getErrorCode(),
                run.getErrorMessage(),
                run.getQueuedAt(),
                run.getStartedAt(),
                run.getFinishedAt(),
                rows);
    }
}
