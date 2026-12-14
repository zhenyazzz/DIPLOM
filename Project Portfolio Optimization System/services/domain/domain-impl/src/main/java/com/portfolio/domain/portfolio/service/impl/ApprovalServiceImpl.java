package com.portfolio.domain.portfolio.service.impl;

import com.portfolio.domain.api.portfolio.dto.ApprovalDecisionRequest;
import com.portfolio.domain.api.portfolio.dto.ApprovalResponse;
import com.portfolio.domain.portfolio.entity.ApprovalEntity;
import com.portfolio.domain.portfolio.entity.OptimizationRunEntity;
import com.portfolio.domain.portfolio.entity.ScenarioEntity;
import com.portfolio.domain.portfolio.repository.ApprovalRepository;
import com.portfolio.domain.portfolio.repository.OptimizationRunRepository;
import com.portfolio.domain.portfolio.repository.ScenarioRepository;
import com.portfolio.domain.portfolio.service.ApprovalService;
import com.portfolio.domain.portfolio.service.PortfolioNotifier;
import com.portfolio.domain.portfolio.support.PortfolioAudit;
import com.portfolio.domain.portfolio.support.PortfolioExceptions;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ApprovalServiceImpl implements ApprovalService {

    private static final Set<String> DECISIONS = Set.of("APPROVED", "REJECTED", "RETURNED");
    private static final Set<String> FILTERS = Set.of("PENDING", "APPROVED", "REJECTED", "RETURNED");
    private static final Set<String> ACCEPTABLE = Set.of("OPTIMAL", "FEASIBLE");

    private final ScenarioRepository scenarios;
    private final OptimizationRunRepository runs;
    private final ApprovalRepository approvals;
    private final PortfolioAudit audit;
    private final PortfolioNotifier notifier;

    @Override
    @Transactional(readOnly = true)
    public List<ApprovalResponse> list(String decision, UUID scenarioId) {
        String normalized = null;
        if (decision != null && !decision.isBlank()) {
            normalized = decision.trim().toUpperCase(Locale.ROOT);
            if (!FILTERS.contains(normalized)) {
                throw PortfolioExceptions.badRequest("INVALID_DECISION", "Approval decision is not supported");
            }
        }
        List<ApprovalEntity> rows;
        if (scenarioId != null && normalized != null) {
            rows = approvals.findByScenarioIdAndDecisionOrderByAssignedAtDesc(scenarioId, normalized);
        } else if (scenarioId != null) {
            rows = approvals.findByScenarioIdOrderByAssignedAtDesc(scenarioId);
        } else if (normalized != null) {
            rows = approvals.findByDecisionOrderByAssignedAtDesc(normalized);
        } else {
            rows = approvals.findAllByOrderByAssignedAtDesc();
        }
        List<ApprovalResponse> result = new ArrayList<>();
        for (ApprovalEntity row : rows) {
            result.add(toResponse(row));
        }
        return result;
    }

    @Override
    @Transactional
    public ApprovalResponse decide(UUID scenarioId, ApprovalDecisionRequest request, UUID actorId) {
        String decision = request.decision().trim().toUpperCase(Locale.ROOT);
        if (!DECISIONS.contains(decision)) {
            throw PortfolioExceptions.badRequest("INVALID_DECISION", "Approval decision is not supported");
        }
        String comment = request.comment().trim();
        if (comment.isEmpty()) {
            throw PortfolioExceptions.badRequest("COMMENT_REQUIRED", "A decision comment is required");
        }
        ScenarioEntity scenario = scenarios.findLockedById(scenarioId)
                .orElseThrow(() -> PortfolioExceptions.notFound("Scenario not found"));
        if ("APPROVED".equals(scenario.getStatus()) || "ARCHIVED".equals(scenario.getStatus())) {
            throw PortfolioExceptions.conflict("SCENARIO_LOCKED", "Approved or archived scenarios cannot be decided again");
        }
        OptimizationRunEntity run = runs.findById(request.runId())
                .orElseThrow(() -> PortfolioExceptions.notFound("Optimization run not found"));
        if (!scenarioId.equals(run.getScenarioId())) {
            throw PortfolioExceptions.badRequest("RUN_SCENARIO_MISMATCH", "Run does not belong to the scenario");
        }
        if ("STALE".equals(run.getStatus())) {
            throw PortfolioExceptions.conflict("STALE_RUN", "Stale runs cannot be approved");
        }
        if (!ACCEPTABLE.contains(run.getStatus())) {
            throw PortfolioExceptions.conflict("RUN_NOT_ACCEPTABLE", "Only a completed optimal run can be decided");
        }
        if (approvals.findByScenarioIdAndRunId(scenarioId, run.getId()).isPresent()) {
            throw PortfolioExceptions.conflict("ALREADY_DECIDED", "This run already has a decision");
        }
        if ("APPROVED".equals(decision) && approvals.existsByScenarioIdAndDecision(scenarioId, "APPROVED")) {
            throw PortfolioExceptions.conflict("ALTERNATIVE_ALREADY_APPROVED", "Another run is already approved");
        }
        ApprovalEntity approval = new ApprovalEntity();
        approval.setScenarioId(scenarioId);
        approval.setRunId(run.getId());
        approval.setDecision(decision);
        approval.setComment(comment);
        approval.setDecidedBy(actorId);
        approval.setDecidedAt(Instant.now());
        approvals.save(approval);
        if ("APPROVED".equals(decision)) {
            scenario.setStatus("APPROVED");
        } else if ("REJECTED".equals(decision)) {
            scenario.setStatus("REJECTED");
        } else {
            scenario.setStatus("READY_FOR_OPTIMIZATION");
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("runId", run.getId().toString());
        payload.put("decision", decision);
        audit.success(actorId, "APPROVAL_DECIDED", "APPROVAL", approval.getId(), payload);
        notifier.decided(scenario.getCreatedBy(), scenario.getId(), scenario.getCode(), decision);
        return toResponse(approval);
    }

    private static ApprovalResponse toResponse(ApprovalEntity approval) {
        return new ApprovalResponse(
                approval.getId(),
                approval.getScenarioId(),
                approval.getRunId(),
                approval.getDecision(),
                approval.getComment(),
                approval.getDecidedBy(),
                approval.getAssignedAt(),
                approval.getDecidedAt());
    }
}
