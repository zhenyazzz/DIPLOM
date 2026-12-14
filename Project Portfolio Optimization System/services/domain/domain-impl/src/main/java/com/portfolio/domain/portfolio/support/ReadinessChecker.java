package com.portfolio.domain.portfolio.support;

import com.portfolio.domain.api.portfolio.dto.ReadinessIssueResponse;
import com.portfolio.domain.api.portfolio.dto.ReadinessResponse;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class ReadinessChecker {

    public static final int MAX_OPTIONAL = 40;
    private static final BigDecimal ONE = BigDecimal.ONE;
    private static final BigDecimal WEIGHT_TOLERANCE = new BigDecimal("0.000001");
    private static final Set<String> BLOCKED_STATUSES = Set.of("ARCHIVED", "REJECTED");

    private ReadinessChecker() {}

    public static ReadinessResponse check(ReadinessInput input) {
        List<ReadinessIssueResponse> issues = new ArrayList<>();
        if (input.modelStatus() == null) {
            issues.add(issue("MODEL_NOT_FOUND", "Scoring model was not found"));
        } else if (!"ACTIVE".equals(input.modelStatus())) {
            issues.add(issue("MODEL_NOT_ACTIVE", "Scoring model must be ACTIVE"));
        }
        if (input.weightSum() == null
                || input.weightSum().subtract(ONE).abs().compareTo(WEIGHT_TOLERANCE) > 0) {
            issues.add(issue("WEIGHTS_INVALID", "Active model weights must sum to 1"));
        }
        if (input.candidates().isEmpty()) {
            issues.add(issue("NO_CANDIDATES", "Scenario has no candidates"));
        }
        Map<UUID, String> flags = new LinkedHashMap<>();
        int optional = 0;
        int mandatory = 0;
        int optimizable = 0;
        BigDecimal mandatoryCost = PortfolioMoney.zeroMoney();
        for (ReadinessCandidate candidate : input.candidates()) {
            String previous = flags.put(candidate.projectId(), candidate.selectionFlag());
            if (previous != null && !previous.equals(candidate.selectionFlag())) {
                issues.add(issue(
                        "CONTRADICTORY_FLAGS", "A project cannot be both mandatory and forbidden"));
            }
            if (candidate.projectStatus() == null || BLOCKED_STATUSES.contains(candidate.projectStatus())) {
                issues.add(issue(
                        "PROJECT_NOT_ELIGIBLE", "Project " + candidate.projectId() + " cannot enter the portfolio"));
            }
            if (candidate.cost() == null || candidate.cost().signum() < 0) {
                issues.add(issue("INVALID_COST", "Project " + candidate.projectId() + " has no usable cost"));
                continue;
            }
            if (SelectionFlags.FORBIDDEN.equals(candidate.selectionFlag())) {
                continue;
            }
            optimizable++;
            if (candidate.score() == null) {
                issues.add(issue("MISSING_SCORE", "Project " + candidate.projectId() + " has no current score"));
            }
            if (SelectionFlags.MANDATORY.equals(candidate.selectionFlag())) {
                mandatory++;
                mandatoryCost = mandatoryCost.add(candidate.cost());
            } else {
                optional++;
            }
        }
        if (!input.candidates().isEmpty() && optimizable == 0) {
            issues.add(issue("NO_CANDIDATES", "Scenario has no optimizable candidates"));
        }
        if (optional > MAX_OPTIONAL) {
            issues.add(issue("TOO_MANY_CANDIDATES", "At most " + MAX_OPTIONAL + " optional candidates are supported"));
        }
        if (input.totalBudget() != null && mandatoryCost.compareTo(input.totalBudget()) > 0) {
            issues.add(issue("MANDATORY_OVER_BUDGET", "Mandatory costs exceed the scenario budget"));
        }
        if (input.maxProjects() != null && mandatory > input.maxProjects()) {
            issues.add(issue("MANDATORY_OVER_CAP", "Mandatory projects exceed the maximum portfolio size"));
        }
        return new ReadinessResponse(issues.isEmpty(), List.copyOf(issues));
    }

    private static ReadinessIssueResponse issue(String code, String message) {
        return new ReadinessIssueResponse(code, message);
    }

    public record ReadinessInput(
            String modelStatus,
            BigDecimal weightSum,
            BigDecimal totalBudget,
            Integer maxProjects,
            List<ReadinessCandidate> candidates) {}

    public record ReadinessCandidate(
            UUID projectId,
            String selectionFlag,
            String projectStatus,
            BigDecimal cost,
            BigDecimal score) {}
}
