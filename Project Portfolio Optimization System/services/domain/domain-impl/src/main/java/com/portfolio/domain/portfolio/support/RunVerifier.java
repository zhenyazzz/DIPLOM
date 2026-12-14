package com.portfolio.domain.portfolio.support;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class RunVerifier {

    private RunVerifier() {}

    public static Verification verify(
            BigDecimal budget,
            Integer maxProjects,
            List<CandidateView> candidates,
            List<LinkView> links,
            String solverStatus,
            List<String> selectedIds,
            BigDecimal solverBudgetUsed) {
        Map<UUID, CandidateView> byId = new LinkedHashMap<>();
        for (CandidateView candidate : candidates) {
            byId.put(candidate.projectId(), candidate);
        }
        if (!"OPTIMAL".equals(solverStatus) && !"INFEASIBLE".equals(solverStatus)) {
            return failed("CALC_RESPONSE_INVALID", "Calc returned an unsupported status", byId, Set.of(), links, budget);
        }
        Set<UUID> selected = new LinkedHashSet<>();
        if (selectedIds != null) {
            for (String raw : selectedIds) {
                UUID projectId;
                try {
                    projectId = UUID.fromString(raw);
                } catch (IllegalArgumentException ex) {
                    return failed("CALC_RESPONSE_INVALID", "Calc returned an unknown project", byId, Set.of(), links, budget);
                }
                if (!byId.containsKey(projectId) || !selected.add(projectId)) {
                    return failed("CALC_RESPONSE_INVALID", "Calc returned an unknown project", byId, Set.of(), links, budget);
                }
            }
        }
        if ("INFEASIBLE".equals(solverStatus)) {
            if (!selected.isEmpty()) {
                return failed("CALC_RESPONSE_INVALID", "Infeasible result selected projects", byId, selected, links, budget);
            }
            return new Verification(
                    "INFEASIBLE",
                    "INFEASIBLE",
                    "No feasible portfolio fits the budget and mandatory projects",
                    PortfolioMoney.zeroMoney(),
                    outcomes(byId, Set.of(), links, budget));
        }
        String errorCode = null;
        String errorMessage = null;
        for (UUID projectId : selected) {
            if (SelectionFlags.FORBIDDEN.equals(byId.get(projectId).flag())) {
                errorCode = "FORBIDDEN_SELECTED";
                errorMessage = "Solver selected a forbidden project";
                break;
            }
        }
        if (errorCode == null) {
            for (CandidateView candidate : byId.values()) {
                if (SelectionFlags.MANDATORY.equals(candidate.flag()) && !selected.contains(candidate.projectId())) {
                    errorCode = "MANDATORY_MISSING";
                    errorMessage = "Solver dropped a mandatory project";
                    break;
                }
            }
        }
        BigDecimal used = PortfolioMoney.zeroMoney();
        for (UUID projectId : selected) {
            used = used.add(money(byId.get(projectId).cost()));
        }
        if (errorCode == null && budget != null && used.compareTo(money(budget)) > 0) {
            errorCode = "BUDGET_EXCEEDED";
            errorMessage = "Selected costs exceed the scenario budget";
        }
        if (errorCode == null) {
            BigDecimal reported = solverBudgetUsed == null
                    ? null
                    : solverBudgetUsed.setScale(PortfolioMoney.MONEY_SCALE, RoundingMode.HALF_UP);
            if (reported == null || reported.compareTo(used) != 0) {
                errorCode = "BUDGET_MISMATCH";
                errorMessage = "Solver budget does not match the selected costs";
            }
        }
        if (errorCode == null && maxProjects != null && selected.size() > maxProjects) {
            errorCode = "MAX_PROJECTS_EXCEEDED";
            errorMessage = "Selected portfolio exceeds the maximum number of projects";
        }
        if (errorCode == null) {
            for (LinkView link : links) {
                boolean fromSelected = selected.contains(link.fromProjectId());
                boolean toSelected = selected.contains(link.toProjectId());
                if ("DEPENDENCY".equals(link.linkType()) && fromSelected && !toSelected) {
                    errorCode = "DEPENDENCY_VIOLATED";
                    errorMessage = "A selected project is missing its dependency";
                    break;
                }
                if ("MUTUAL_EXCLUSION".equals(link.linkType()) && fromSelected && toSelected) {
                    errorCode = "MUTEX_VIOLATED";
                    errorMessage = "Two mutually exclusive projects were both selected";
                    break;
                }
            }
        }
        if (errorCode != null) {
            return new Verification(errorCode.equals("INFEASIBLE") ? "INFEASIBLE" : "FAILED", errorCode, errorMessage, used, outcomes(byId, selected, links, budget));
        }
        return new Verification("OPTIMAL", null, null, used, outcomes(byId, selected, links, budget));
    }

    private static Verification failed(
            String code,
            String message,
            Map<UUID, CandidateView> byId,
            Set<UUID> selected,
            List<LinkView> links,
            BigDecimal budget) {
        return new Verification("FAILED", code, message, PortfolioMoney.zeroMoney(), outcomes(byId, selected, links, budget));
    }

    private static List<ItemOutcome> outcomes(
            Map<UUID, CandidateView> byId,
            Set<UUID> selected,
            List<LinkView> links,
            BigDecimal budget) {
        BigDecimal used = PortfolioMoney.zeroMoney();
        for (UUID projectId : selected) {
            CandidateView candidate = byId.get(projectId);
            if (candidate != null) {
                used = used.add(money(candidate.cost()));
            }
        }
        BigDecimal remaining = budget == null ? PortfolioMoney.zeroMoney() : money(budget).subtract(used);
        List<ItemOutcome> items = new ArrayList<>();
        for (CandidateView candidate : byId.values()) {
            boolean chosen = selected.contains(candidate.projectId());
            items.add(new ItemOutcome(
                    candidate.projectId(),
                    chosen,
                    PortfolioMoney.score(candidate.score()),
                    money(candidate.cost()),
                    reason(candidate, chosen, selected, links, remaining)));
        }
        return List.copyOf(items);
    }

    private static String reason(
            CandidateView candidate,
            boolean selected,
            Set<UUID> selectedIds,
            List<LinkView> links,
            BigDecimal remaining) {
        if (SelectionFlags.FORBIDDEN.equals(candidate.flag())) {
            return "FORBIDDEN";
        }
        if (selected && SelectionFlags.MANDATORY.equals(candidate.flag())) {
            return "MANDATORY";
        }
        if (selected) {
            return "SELECTED";
        }
        for (LinkView link : links) {
            if (!"MUTUAL_EXCLUSION".equals(link.linkType())) {
                continue;
            }
            if (link.fromProjectId().equals(candidate.projectId()) && selectedIds.contains(link.toProjectId())) {
                return "MUTEX";
            }
            if (link.toProjectId().equals(candidate.projectId()) && selectedIds.contains(link.fromProjectId())) {
                return "MUTEX";
            }
        }
        if (candidate.cost() != null && money(candidate.cost()).compareTo(remaining) > 0) {
            return "BUDGET";
        }
        return "NOT_SELECTED";
    }

    private static BigDecimal money(BigDecimal value) {
        if (value == null) {
            return PortfolioMoney.zeroMoney();
        }
        return value.setScale(PortfolioMoney.MONEY_SCALE, RoundingMode.HALF_UP);
    }

    public record CandidateView(UUID projectId, String flag, BigDecimal score, BigDecimal cost) {}

    public record LinkView(UUID fromProjectId, UUID toProjectId, String linkType) {}

    public record ItemOutcome(UUID projectId, boolean selected, BigDecimal score, BigDecimal cost, String reason) {}

    public record Verification(
            String runStatus,
            String errorCode,
            String errorMessage,
            BigDecimal budgetUsed,
            List<ItemOutcome> items) {}
}
