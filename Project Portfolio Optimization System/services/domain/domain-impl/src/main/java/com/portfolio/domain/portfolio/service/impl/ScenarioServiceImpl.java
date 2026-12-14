package com.portfolio.domain.portfolio.service.impl;

import com.portfolio.domain.api.portfolio.dto.AddScenarioItemRequest;
import com.portfolio.domain.api.portfolio.dto.CreateScenarioRequest;
import com.portfolio.domain.api.portfolio.dto.ReadinessResponse;
import com.portfolio.domain.api.portfolio.dto.ScenarioItemResponse;
import com.portfolio.domain.api.portfolio.dto.ScenarioResponse;
import com.portfolio.domain.api.portfolio.dto.UpdateScenarioConstraintsRequest;
import com.portfolio.domain.api.portfolio.dto.UpdateScenarioItemRequest;
import com.portfolio.domain.messaging.StaleRunMarker;
import com.portfolio.domain.reference.entity.BudgetPeriodEntity;
import com.portfolio.domain.portfolio.entity.ScenarioEntity;
import com.portfolio.domain.portfolio.entity.ScenarioItemEntity;
import com.portfolio.domain.portfolio.entity.ScenarioItemId;
import com.portfolio.domain.reference.repository.BudgetPeriodRepository;
import com.portfolio.domain.portfolio.repository.ScenarioItemRepository;
import com.portfolio.domain.portfolio.repository.ScenarioRepository;
import com.portfolio.domain.portfolio.service.PortfolioNotifier;
import com.portfolio.domain.portfolio.service.ScenarioService;
import com.portfolio.domain.portfolio.service.ScenarioWorkspace;
import com.portfolio.domain.portfolio.service.ScenarioWorkspace.Loaded;
import com.portfolio.domain.portfolio.support.PortfolioAudit;
import com.portfolio.domain.portfolio.support.PortfolioExceptions;
import com.portfolio.domain.portfolio.support.PortfolioMoney;
import com.portfolio.domain.portfolio.support.SelectionFlags;
import com.portfolio.domain.project.entity.ProjectEntity;
import com.portfolio.domain.project.repository.ProjectRepository;
import com.portfolio.domain.scoring.entity.ScoringModelEntity;
import com.portfolio.domain.scoring.repository.ScoringModelRepository;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ScenarioServiceImpl implements ScenarioService {

    private static final Set<String> STATUSES = Set.of(
            "DRAFT",
            "READY_FOR_OPTIMIZATION",
            "OPTIMIZING",
            "OPTIMIZED",
            "IN_REVIEW",
            "APPROVED",
            "REJECTED",
            "ARCHIVED");
    private static final Set<String> BLOCKED_PROJECTS = Set.of("ARCHIVED", "REJECTED");

    private final ScenarioRepository scenarios;
    private final ScenarioItemRepository items;
    private final BudgetPeriodRepository periods;
    private final ScoringModelRepository models;
    private final ProjectRepository projects;
    private final ScenarioWorkspace workspace;
    private final StaleRunMarker stale;
    private final PortfolioAudit audit;
    private final PortfolioNotifier notifier;

    @Override
    @Transactional
    public ScenarioResponse create(CreateScenarioRequest request, UUID actorId) {
        String code = requiredText(request.code(), 60, "INVALID_CODE", "Scenario code is required");
        String name = requiredText(request.name(), 200, "INVALID_NAME", "Scenario name is required");
        BudgetPeriodEntity period = periods.findById(request.budgetPeriodId())
                .orElseThrow(() -> PortfolioExceptions.notFound("Budget period not found"));
        if (!"OPEN".equals(period.getStatus())) {
            throw PortfolioExceptions.badRequest("PERIOD_NOT_OPEN", "Budget period must be OPEN");
        }
        ScoringModelEntity model = models.findById(request.scoringModelId())
                .orElseThrow(() -> PortfolioExceptions.notFound("Scoring model not found"));
        if (!"ACTIVE".equals(model.getStatus())) {
            throw PortfolioExceptions.badRequest("MODEL_NOT_ACTIVE", "Scoring model must be ACTIVE");
        }
        if (scenarios.existsByCode(code)) {
            throw PortfolioExceptions.conflict("DUPLICATE_CODE", "Scenario code already exists");
        }
        ScenarioEntity scenario = new ScenarioEntity();
        scenario.setCode(code);
        scenario.setName(name);
        scenario.setBudgetPeriodId(period.getId());
        scenario.setScoringModelId(model.getId());
        scenario.setFinancialSnapshotId(request.financialSnapshotId());
        scenario.setTotalBudget(PortfolioMoney.money(request.totalBudget()));
        scenario.setMaxProjects(cap(request.maxProjects()));
        scenario.setStatus("DRAFT");
        scenario.setCreatedBy(actorId);
        scenario.setVersion(1L);
        try {
            scenarios.saveAndFlush(scenario);
        } catch (DataIntegrityViolationException ex) {
            throw PortfolioExceptions.conflict("DUPLICATE_CODE", "Scenario code already exists");
        }
        audit.success(actorId, "SCENARIO_CREATED", "SCENARIO", scenario.getId(), Map.of("code", code));
        return toResponse(scenario, workspace.load(scenario), true);
    }

    @Override
    @Transactional(readOnly = true)
    public com.portfolio.domain.api.portfolio.dto.ScenarioListResponse list(
            String status, String q, Integer page, Integer size) {
        List<ScenarioEntity> rows;
        if (status == null || status.isBlank()) {
            rows = scenarios.findAllByOrderByCreatedAtDesc();
        } else {
            String normalized = status.trim().toUpperCase(Locale.ROOT);
            if (!STATUSES.contains(normalized)) {
                throw PortfolioExceptions.badRequest("INVALID_STATUS", "Scenario status is not supported");
            }
            rows = scenarios.findByStatusOrderByCreatedAtDesc(normalized);
        }
        String needle = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        if (!needle.isEmpty()) {
            rows = rows.stream()
                    .filter(scenario -> contains(scenario.getCode(), needle) || contains(scenario.getName(), needle))
                    .toList();
        }
        int pageSize = size == null || size < 1 ? 50 : Math.min(size, 100);
        int pageIndex = page == null || page < 0 ? 0 : page;
        int from = Math.min(pageIndex * pageSize, rows.size());
        int to = Math.min(from + pageSize, rows.size());
        List<ScenarioResponse> result = new ArrayList<>();
        for (ScenarioEntity scenario : rows.subList(from, to)) {
            result.add(toResponse(scenario, null, false));
        }
        return new com.portfolio.domain.api.portfolio.dto.ScenarioListResponse(result, rows.size());
    }

    private static boolean contains(String value, String needle) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(needle);
    }

    @Override
    @Transactional
    public ScenarioResponse get(UUID id) {
        ScenarioEntity scenario = require(id);
        workspace.refreshSnapshot(scenario);
        return toResponse(scenario, workspace.load(scenario), true);
    }

    @Override
    @Transactional
    public ScenarioResponse updateConstraints(UUID id, UpdateScenarioConstraintsRequest request, UUID actorId) {
        ScenarioEntity scenario = locked(id);
        requireEditable(scenario);
        scenario.setTotalBudget(PortfolioMoney.money(request.totalBudget()));
        scenario.setMaxProjects(cap(request.maxProjects()));
        touch(scenario, actorId);
        audit.success(actorId, "SCENARIO_UPDATED", "SCENARIO", scenario.getId(), Map.of("field", "constraints"));
        return toResponse(scenario, workspace.load(scenario), true);
    }

    @Override
    @Transactional
    public ScenarioResponse addItem(UUID id, AddScenarioItemRequest request, UUID actorId) {
        ScenarioEntity scenario = locked(id);
        requireEditable(scenario);
        ProjectEntity project = requireEligible(request.projectId());
        String flag = SelectionFlags.resolve(request.selectionFlag(), request.mandatory(), request.forbidden());
        ScenarioItemId itemId = new ScenarioItemId(scenario.getId(), project.getId());
        if (items.existsById(itemId)) {
            throw PortfolioExceptions.conflict("ITEM_EXISTS", "Project is already in the scenario");
        }
        ScenarioItemEntity item = new ScenarioItemEntity();
        item.setId(itemId);
        item.setSelectionFlag(flag);
        item.setAddedBy(actorId);
        items.save(item);
        touch(scenario, actorId);
        audit.success(actorId, "SCENARIO_UPDATED", "SCENARIO", scenario.getId(), Map.of(
                "projectId", project.getId().toString(),
                "selectionFlag", flag));
        return toResponse(scenario, workspace.load(scenario), true);
    }

    @Override
    @Transactional
    public ScenarioResponse updateItem(UUID id, UUID projectId, UpdateScenarioItemRequest request, UUID actorId) {
        ScenarioEntity scenario = locked(id);
        requireEditable(scenario);
        ScenarioItemEntity item = items.findById(new ScenarioItemId(scenario.getId(), projectId))
                .orElseThrow(() -> PortfolioExceptions.notFound("Scenario item not found"));
        String flag = SelectionFlags.resolve(request.selectionFlag(), request.mandatory(), request.forbidden());
        item.setSelectionFlag(flag);
        touch(scenario, actorId);
        audit.success(actorId, "SCENARIO_UPDATED", "SCENARIO", scenario.getId(), Map.of(
                "projectId", projectId.toString(),
                "selectionFlag", flag));
        return toResponse(scenario, workspace.load(scenario), true);
    }

    @Override
    @Transactional
    public void removeItem(UUID id, UUID projectId, UUID actorId) {
        ScenarioEntity scenario = locked(id);
        requireEditable(scenario);
        ScenarioItemId itemId = new ScenarioItemId(scenario.getId(), projectId);
        ScenarioItemEntity item = items.findById(itemId)
                .orElseThrow(() -> PortfolioExceptions.notFound("Scenario item not found"));
        items.delete(item);
        touch(scenario, actorId);
        audit.success(actorId, "SCENARIO_UPDATED", "SCENARIO", scenario.getId(), Map.of(
                "projectId", projectId.toString(),
                "removed", true));
    }

    @Override
    @Transactional
    public ReadinessResponse readiness(UUID id) {
        ScenarioEntity scenario = require(id);
        workspace.refreshSnapshot(scenario);
        return workspace.readiness(workspace.load(scenario));
    }

    private ScenarioEntity require(UUID id) {
        return scenarios.findById(id).orElseThrow(() -> PortfolioExceptions.notFound("Scenario not found"));
    }

    private ScenarioEntity locked(UUID id) {
        return scenarios.findLockedById(id).orElseThrow(() -> PortfolioExceptions.notFound("Scenario not found"));
    }

    private ProjectEntity requireEligible(UUID projectId) {
        ProjectEntity project = projects.findWithDepartmentById(projectId)
                .orElseThrow(() -> PortfolioExceptions.notFound("Project not found"));
        if (BLOCKED_PROJECTS.contains(project.getStatus())) {
            throw PortfolioExceptions.badRequest("PROJECT_NOT_ELIGIBLE", "Project cannot enter the portfolio");
        }
        return project;
    }

    private void requireEditable(ScenarioEntity scenario) {
        if ("APPROVED".equals(scenario.getStatus()) || "ARCHIVED".equals(scenario.getStatus())) {
            throw PortfolioExceptions.conflict("SCENARIO_LOCKED", "Approved or archived scenarios cannot be edited");
        }
    }

    private void touch(ScenarioEntity scenario, UUID actorId) {
        long current = scenario.getVersion() == null ? 1L : scenario.getVersion();
        scenario.setVersion(current + 1L);
        if (!"DRAFT".equals(scenario.getStatus())) {
            scenario.setStatus("DRAFT");
        }
        int staled = stale.markStaleForScenario(scenario.getId());
        if (staled > 0) {
            notifier.runsStale(scenario.getCreatedBy(), scenario.getId(), scenario.getCode());
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("count", staled);
            payload.put("actorId", actorId.toString());
            audit.success(actorId, "RUN_STALE", "SCENARIO", scenario.getId(), payload);
        }
    }

    private static Integer cap(Integer maxProjects) {
        if (maxProjects == null) {
            return null;
        }
        if (maxProjects < 1) {
            throw PortfolioExceptions.badRequest("INVALID_MAX_PROJECTS", "Maximum projects must be at least 1");
        }
        return maxProjects;
    }

    private static String requiredText(String value, int max, String code, String message) {
        if (value == null || value.trim().isEmpty()) {
            throw PortfolioExceptions.badRequest(code, message);
        }
        String trimmed = value.trim();
        if (trimmed.length() > max) {
            throw PortfolioExceptions.badRequest(code, message);
        }
        return trimmed;
    }

    private ScenarioResponse toResponse(ScenarioEntity scenario, Loaded loaded, boolean detailed) {
        List<ScenarioItemResponse> itemRows = List.of();
        ReadinessResponse readiness = null;
        if (detailed && loaded != null) {
            itemRows = new ArrayList<>();
            for (ScenarioItemEntity item : loaded.items()) {
                ProjectEntity project = loaded.projects().get(item.getId().getProjectId());
                itemRows.add(new ScenarioItemResponse(
                        item.getId().getProjectId(),
                        project == null ? null : project.getCode(),
                        project == null ? null : project.getTitle(),
                        item.getSelectionFlag(),
                        project == null ? null : project.getRequestedBudget()));
            }
            readiness = workspace.readiness(loaded);
        }
        return new ScenarioResponse(
                scenario.getId(),
                scenario.getCode(),
                scenario.getName(),
                scenario.getBudgetPeriodId(),
                scenario.getScoringModelId(),
                scenario.getFinancialSnapshotId(),
                scenario.getTotalBudget(),
                scenario.getMaxProjects(),
                scenario.getStatus(),
                scenario.getVersion() == null ? 0L : scenario.getVersion(),
                scenario.getCreatedBy(),
                scenario.getCreatedAt(),
                scenario.getUpdatedAt(),
                itemRows,
                readiness);
    }
}
