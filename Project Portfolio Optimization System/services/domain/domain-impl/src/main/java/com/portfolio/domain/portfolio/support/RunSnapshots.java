package com.portfolio.domain.portfolio.support;

import com.portfolio.domain.project.entity.ProjectLinkEntity;
import com.portfolio.domain.portfolio.entity.ScenarioEntity;
import com.portfolio.domain.portfolio.entity.ScenarioItemEntity;
import com.portfolio.domain.project.entity.ProjectEntity;
import com.portfolio.domain.scoring.entity.ModelWeightEntity;
import com.portfolio.domain.scoring.entity.ScoringModelEntity;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

public final class RunSnapshots {

    public static final String ALGORITHM = "BINARY_DP";
    public static final String ALGORITHM_VERSION = "1";

    private RunSnapshots() {}

    public static Map<String, Object> build(
            ScenarioEntity scenario,
            ScoringModelEntity model,
            List<ModelWeightEntity> weights,
            List<ScenarioItemEntity> items,
            Map<UUID, ProjectEntity> projects,
            Map<UUID, BigDecimal> scores,
            List<ProjectLinkEntity> links) {
        Map<String, Object> snapshot = new TreeMap<>();
        snapshot.put("algorithmCode", ALGORITHM);
        snapshot.put("algorithmVersion", ALGORITHM_VERSION);
        snapshot.put("budgetPeriodId", scenario.getBudgetPeriodId().toString());
        snapshot.put("costSource", "REQUESTED_BUDGET");
        snapshot.put("maxProjects", scenario.getMaxProjects());
        snapshot.put("scenarioCode", scenario.getCode());
        snapshot.put("scenarioId", scenario.getId().toString());
        snapshot.put("scenarioName", scenario.getName());
        snapshot.put("scenarioVersion", scenario.getVersion());
        snapshot.put("totalBudget", scenario.getTotalBudget().toPlainString());
        if (scenario.getFinancialSnapshotId() != null) {
            snapshot.put("financialSnapshotId", scenario.getFinancialSnapshotId().toString());
        }
        snapshot.put("scoringModel", modelNode(model, weights));
        List<Map<String, Object>> candidates = new ArrayList<>();
        Set<UUID> projectIds = new java.util.LinkedHashSet<>();
        for (ScenarioItemEntity item : items) {
            UUID projectId = item.getId().getProjectId();
            projectIds.add(projectId);
            ProjectEntity project = projects.get(projectId);
            BigDecimal score = scores.get(projectId);
            Map<String, Object> row = new TreeMap<>();
            row.put("cost", PortfolioMoney.money(project.getRequestedBudget()).toPlainString());
            if (project.getDepartment() != null) {
                row.put("departmentCode", project.getDepartment().getCode());
                row.put("departmentName", project.getDepartment().getName());
            }
            row.put("projectCode", project.getCode());
            row.put("projectId", projectId.toString());
            row.put("projectTitle", project.getTitle());
            row.put("score", PortfolioMoney.score(score).toPlainString());
            row.put("selectionFlag", item.getSelectionFlag());
            candidates.add(row);
        }
        candidates.sort(Comparator.comparing(row -> String.valueOf(row.get("projectId"))));
        snapshot.put("candidates", candidates);
        snapshot.put("links", linkNodes(links, projectIds));
        return snapshot;
    }

    private static Map<String, Object> modelNode(ScoringModelEntity model, List<ModelWeightEntity> weights) {
        Map<String, Object> node = new TreeMap<>();
        node.put("code", model.getCode());
        node.put("id", model.getId().toString());
        node.put("versionNo", model.getVersionNo());
        List<Map<String, Object>> rows = new ArrayList<>();
        for (ModelWeightEntity weight : weights) {
            Map<String, Object> row = new TreeMap<>();
            row.put("criterionId", weight.getId().getCriterionId().toString());
            row.put("weight", weight.getWeight().setScale(8, RoundingMode.HALF_UP).toPlainString());
            rows.add(row);
        }
        rows.sort(Comparator.comparing(row -> String.valueOf(row.get("criterionId"))));
        node.put("weights", rows);
        return node;
    }

    private static List<Map<String, Object>> linkNodes(List<ProjectLinkEntity> links, Set<UUID> projectIds) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (ProjectLinkEntity link : links) {
            if (!projectIds.contains(link.getFromProjectId()) || !projectIds.contains(link.getToProjectId())) {
                continue;
            }
            Map<String, Object> row = new TreeMap<>();
            row.put("fromProjectId", link.getFromProjectId().toString());
            row.put("linkType", link.getLinkType());
            row.put("toProjectId", link.getToProjectId().toString());
            rows.add(row);
        }
        rows.sort(Comparator
                .comparing((Map<String, Object> row) -> String.valueOf(row.get("fromProjectId")))
                .thenComparing(row -> String.valueOf(row.get("toProjectId")))
                .thenComparing(row -> String.valueOf(row.get("linkType"))));
        return rows;
    }
}
