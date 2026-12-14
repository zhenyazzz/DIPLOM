package com.portfolio.domain.portfolio.support;

import tools.jackson.databind.JsonNode;
import com.portfolio.domain.api.portfolio.dto.DepartmentPortfolioSlice;
import com.portfolio.domain.api.portfolio.dto.ReportLineResponse;
import com.portfolio.domain.portfolio.entity.RunItemEntity;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

public final class ReportComposer {

    private ReportComposer() {}

    public static ComposedReport compose(
            JsonNode snapshot,
            List<RunItemEntity> items,
            BigDecimal budgetUsed,
            BigDecimal objectiveValue) {
        Map<UUID, JsonNode> candidates = new LinkedHashMap<>();
        JsonNode candidateNode = snapshot == null ? null : snapshot.get("candidates");
        if (candidateNode != null && candidateNode.isArray()) {
            for (JsonNode candidate : candidateNode) {
                if (candidate.hasNonNull("projectId")) {
                    candidates.put(UUID.fromString(candidate.get("projectId").asText()), candidate);
                }
            }
        }
        List<ReportLineResponse> composition = new ArrayList<>();
        List<ReportLineResponse> excluded = new ArrayList<>();
        Map<String, DepartmentAccumulator> departments = new TreeMap<>();
        for (RunItemEntity item : items) {
            JsonNode candidate = candidates.get(item.getId().getProjectId());
            ReportLineResponse line = line(item, candidate);
            if (item.isSelected()) {
                composition.add(line);
                String code = line.departmentCode() == null ? "" : line.departmentCode();
                departments.computeIfAbsent(code, key -> new DepartmentAccumulator(
                                line.departmentCode(),
                                candidate == null ? null : text(candidate, "departmentName")))
                        .add(line.cost());
            } else {
                excluded.add(line);
            }
        }
        composition.sort(Comparator.comparing(ReportLineResponse::projectId));
        excluded.sort(Comparator.comparing(ReportLineResponse::projectId));
        List<DepartmentPortfolioSlice> slices = new ArrayList<>();
        for (DepartmentAccumulator accumulator : departments.values()) {
            slices.add(accumulator.toSlice());
        }
        BigDecimal totalBudget = snapshot != null && snapshot.hasNonNull("totalBudget")
                ? new BigDecimal(snapshot.get("totalBudget").asText())
                : PortfolioMoney.zeroMoney();
        return new ComposedReport(totalBudget, budgetUsed, objectiveValue, composition, excluded, slices);
    }

    public static Map<String, Object> document(UUID scenarioId, UUID runId, ComposedReport report) {
        Map<String, Object> document = new TreeMap<>();
        document.put("budgetUsed", plain(report.budgetUsed()));
        document.put("byDepartment", slices(report.byDepartment()));
        document.put("composition", lines(report.composition()));
        document.put("excluded", lines(report.excluded()));
        document.put("objectiveValue", plain(report.objectiveValue()));
        document.put("runId", runId.toString());
        document.put("scenarioId", scenarioId.toString());
        document.put("totalBudget", plain(report.totalBudget()));
        return document;
    }

    private static ReportLineResponse line(RunItemEntity item, JsonNode candidate) {
        return new ReportLineResponse(
                item.getId().getProjectId(),
                text(candidate, "projectCode"),
                text(candidate, "projectTitle"),
                text(candidate, "departmentCode"),
                text(candidate, "selectionFlag"),
                item.isSelected(),
                item.getScore(),
                item.getCost(),
                item.getSelectionReason());
    }

    private static List<Map<String, Object>> lines(List<ReportLineResponse> rows) {
        List<Map<String, Object>> mapped = new ArrayList<>();
        for (ReportLineResponse row : rows) {
            Map<String, Object> node = new TreeMap<>();
            node.put("cost", plain(row.cost()));
            node.put("departmentCode", row.departmentCode());
            node.put("projectCode", row.projectCode());
            node.put("projectId", row.projectId().toString());
            node.put("score", plain(row.score()));
            node.put("selected", row.selected());
            node.put("selectionFlag", row.selectionFlag());
            node.put("selectionReason", row.selectionReason());
            node.put("title", row.title());
            mapped.add(node);
        }
        return mapped;
    }

    private static List<Map<String, Object>> slices(List<DepartmentPortfolioSlice> rows) {
        List<Map<String, Object>> mapped = new ArrayList<>();
        for (DepartmentPortfolioSlice row : rows) {
            Map<String, Object> node = new TreeMap<>();
            node.put("budgetUsed", plain(row.budgetUsed()));
            node.put("departmentCode", row.departmentCode());
            node.put("departmentName", row.departmentName());
            node.put("projectCount", row.projectCount());
            mapped.add(node);
        }
        return mapped;
    }

    private static String text(JsonNode node, String field) {
        if (node == null || !node.hasNonNull(field)) {
            return null;
        }
        String value = node.get(field).asText();
        return value.isBlank() ? null : value;
    }

    private static String plain(BigDecimal value) {
        return value == null ? null : value.toPlainString();
    }

    public record ComposedReport(
            BigDecimal totalBudget,
            BigDecimal budgetUsed,
            BigDecimal objectiveValue,
            List<ReportLineResponse> composition,
            List<ReportLineResponse> excluded,
            List<DepartmentPortfolioSlice> byDepartment) {}

    private static final class DepartmentAccumulator {
        private final String code;
        private final String name;
        private int count;
        private BigDecimal budget = PortfolioMoney.zeroMoney();

        private DepartmentAccumulator(String code, String name) {
            this.code = code;
            this.name = name;
        }

        private void add(BigDecimal cost) {
            count++;
            if (cost != null) {
                budget = budget.add(cost);
            }
        }

        private DepartmentPortfolioSlice toSlice() {
            return new DepartmentPortfolioSlice(code, name, count, budget);
        }
    }
}
