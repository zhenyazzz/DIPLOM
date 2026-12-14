package com.portfolio.domain.portfolio.service;

import com.portfolio.contracts.finance.PublishedSnapshot;
import com.portfolio.domain.api.portfolio.dto.ReadinessResponse;
import com.portfolio.domain.integration.FinanceClient;
import com.portfolio.domain.messaging.StaleRunMarker;
import com.portfolio.domain.project.entity.ProjectLinkEntity;
import com.portfolio.domain.portfolio.entity.ScenarioEntity;
import com.portfolio.domain.portfolio.entity.ScenarioItemEntity;
import com.portfolio.domain.project.repository.ProjectLinkRepository;
import com.portfolio.domain.portfolio.repository.ScenarioItemRepository;
import com.portfolio.domain.portfolio.support.ReadinessChecker;
import com.portfolio.domain.portfolio.support.ReadinessChecker.ReadinessCandidate;
import com.portfolio.domain.portfolio.support.ReadinessChecker.ReadinessInput;
import com.portfolio.domain.project.entity.ProjectEntity;
import com.portfolio.domain.project.repository.ProjectRepository;
import com.portfolio.domain.scoring.entity.ModelWeightEntity;
import com.portfolio.domain.scoring.entity.ProjectScoreEntity;
import com.portfolio.domain.scoring.entity.ScoringModelEntity;
import com.portfolio.domain.scoring.repository.ModelWeightRepository;
import com.portfolio.domain.scoring.repository.ProjectScoreRepository;
import com.portfolio.domain.scoring.repository.ScoringModelRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ScenarioWorkspace {

    private final ScenarioItemRepository items;
    private final ScoringModelRepository models;
    private final ModelWeightRepository weights;
    private final ProjectRepository projects;
    private final ProjectScoreRepository scores;
    private final ProjectLinkRepository links;
    private final FinanceClient finance;
    private final StaleRunMarker stale;

    public Loaded load(ScenarioEntity scenario) {
        List<ScenarioItemEntity> scenarioItems = items.findByIdScenarioIdOrderByIdProjectIdAsc(scenario.getId());
        ScoringModelEntity model = models.findById(scenario.getScoringModelId()).orElse(null);
        List<ModelWeightEntity> modelWeights = model == null
                ? List.of()
                : weights.findByIdModelIdOrderBySortOrderAsc(model.getId());
        BigDecimal weightSum = BigDecimal.ZERO;
        for (ModelWeightEntity weight : modelWeights) {
            if (weight.getWeight() != null) {
                weightSum = weightSum.add(weight.getWeight());
            }
        }
        Set<UUID> projectIds = new LinkedHashSet<>();
        for (ScenarioItemEntity item : scenarioItems) {
            projectIds.add(item.getId().getProjectId());
        }
        Map<UUID, ProjectEntity> projectById = new HashMap<>();
        if (!projectIds.isEmpty()) {
            for (ProjectEntity project : projects.findWithDepartmentByIdIn(projectIds)) {
                projectById.put(project.getId(), project);
            }
        }
        Map<UUID, BigDecimal> scoreByProject = new HashMap<>();
        if (model != null) {
            for (ProjectScoreEntity score : scores.findByModelIdAndCurrentTrueOrderByTotalScoreDesc(model.getId())) {
                scoreByProject.putIfAbsent(score.getProjectId(), score.getTotalScore());
            }
        }
        List<ProjectLinkEntity> related = projectIds.isEmpty() ? List.of() : links.findTouching(projectIds);
        return new Loaded(scenario, model, modelWeights, weightSum, scenarioItems, projectById, scoreByProject, related);
    }

    public ReadinessResponse readiness(Loaded loaded) {
        List<ReadinessCandidate> candidates = new ArrayList<>();
        for (ScenarioItemEntity item : loaded.items()) {
            ProjectEntity project = loaded.projects().get(item.getId().getProjectId());
            candidates.add(new ReadinessCandidate(
                    item.getId().getProjectId(),
                    item.getSelectionFlag(),
                    project == null ? null : project.getStatus(),
                    project == null ? null : project.getRequestedBudget(),
                    loaded.scores().get(item.getId().getProjectId())));
        }
        return ReadinessChecker.check(new ReadinessInput(
                loaded.model() == null ? null : loaded.model().getStatus(),
                loaded.model() == null ? null : loaded.weightSum(),
                loaded.scenario().getTotalBudget(),
                loaded.scenario().getMaxProjects(),
                candidates));
    }

    public void refreshSnapshot(ScenarioEntity scenario) {
        if (scenario.getFinancialSnapshotId() == null) {
            return;
        }
        try {
            PublishedSnapshot published = finance.publishedSnapshot();
            if (published.getId().isBlank()) {
                return;
            }
            UUID current = UUID.fromString(published.getId());
            if (!current.equals(scenario.getFinancialSnapshotId())) {
                stale.markStaleForScenario(scenario.getId());
                scenario.setFinancialSnapshotId(current);
            }
        } catch (RuntimeException ex) {
            log.warn("Published snapshot check failed for {}: {}", scenario.getId(), ex.getMessage());
        }
    }

    public record Loaded(
            ScenarioEntity scenario,
            ScoringModelEntity model,
            List<ModelWeightEntity> weights,
            BigDecimal weightSum,
            List<ScenarioItemEntity> items,
            Map<UUID, ProjectEntity> projects,
            Map<UUID, BigDecimal> scores,
            List<ProjectLinkEntity> links) {}
}
