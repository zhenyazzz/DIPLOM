package com.portfolio.domain.project.service.impl;

import com.portfolio.domain.api.project.dto.GoalContributionInput;
import com.portfolio.domain.api.project.dto.ProjectCardResponse;
import com.portfolio.domain.api.project.dto.RegisterProjectRequest;
import com.portfolio.domain.api.project.dto.UpdateProjectRequest;
import com.portfolio.domain.audit.service.AuditService;
import com.portfolio.domain.audit.support.AuditActions;
import com.portfolio.domain.audit.support.AuditDetails;
import com.portfolio.domain.audit.support.AuditEntities;
import com.portfolio.domain.audit.support.AuditOutcomes;
import com.portfolio.domain.error.DomainException;
import com.portfolio.common.security.context.SecuritySupport;
import com.portfolio.common.security.context.UnauthenticatedException;
import com.portfolio.domain.project.entity.ProjectEntity;
import com.portfolio.domain.project.entity.ProjectGoalEntity;
import com.portfolio.domain.project.entity.ProjectGoalId;
import com.portfolio.domain.project.repository.ProjectGoalRepository;
import com.portfolio.domain.project.repository.ProjectRepository;
import com.portfolio.domain.project.service.ProjectEventPublisher;
import com.portfolio.domain.project.service.ProjectLifecycleService;
import com.portfolio.domain.project.service.ProjectQueryService;
import com.portfolio.domain.project.support.ProjectCurrency;
import com.portfolio.domain.project.support.ProjectRiskCategories;
import com.portfolio.domain.project.support.ProjectStatuses;
import com.portfolio.domain.reference.entity.DepartmentEntity;
import com.portfolio.contracts.PortfolioEvents;
import com.portfolio.domain.reference.entity.StrategicGoalEntity;
import com.portfolio.common.security.trace.ScenarioLog;
import com.portfolio.domain.reference.repository.DepartmentRepository;
import com.portfolio.domain.reference.repository.StrategicGoalRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Locale;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class ProjectLifecycleServiceImpl implements ProjectLifecycleService {

    private static final Set<String> SUBMIT_FROM = Set.of(ProjectStatuses.DRAFT, ProjectStatuses.RETURNED_FOR_REVISION);
    private static final Set<String> START_REVIEW_FROM = Set.of(ProjectStatuses.SUBMITTED);
    private static final Set<String> COMPLETE_EVALUATION_FROM = Set.of(ProjectStatuses.UNDER_REVIEW);
    private static final Set<String> APPROVE_FROM = Set.of(ProjectStatuses.EVALUATED);
    private static final Set<String> RETURN_OR_REJECT_FROM =
            Set.of(ProjectStatuses.SUBMITTED, ProjectStatuses.UNDER_REVIEW, ProjectStatuses.EVALUATED);
    private static final Set<String> ARCHIVE_FROM =
            Set.of(ProjectStatuses.DRAFT, ProjectStatuses.REJECTED, ProjectStatuses.RETURNED_FOR_REVISION);
    private static final Set<String> UNARCHIVE_FROM = Set.of(ProjectStatuses.ARCHIVED);
    private static final Set<String> UPDATE_FROM =
            Set.of(ProjectStatuses.DRAFT, ProjectStatuses.RETURNED_FOR_REVISION);

    private final ProjectRepository projects;
    private final ProjectGoalRepository goals;
    private final DepartmentRepository departments;
    private final StrategicGoalRepository strategicGoals;
    private final ProjectQueryService queries;
    private final ProjectEventPublisher events;
    private final AuditService audit;
    private final SecuritySupport security;

    public ProjectCardResponse register(RegisterProjectRequest request) {
        validateRegister(request);
        DepartmentEntity department = departments
                .findById(request.departmentId())
                .orElseThrow(() -> badRequest("UNKNOWN_DEPARTMENT", "Department not found"));
        Set<UUID> goalIds = request.goals().stream()
                .map(GoalContributionInput::goalId)
                .collect(Collectors.toCollection(HashSet::new));
        if (goalIds.size() != request.goals().size()) {
            throw badRequest("DUPLICATE_GOAL", "Strategic goals must be unique for a project");
        }
        List<StrategicGoalEntity> foundGoals = goalIds.stream()
                .map(goalId -> strategicGoals
                        .findById(goalId)
                        .orElseThrow(() -> badRequest("UNKNOWN_STRATEGIC_GOAL", "Strategic goal not found")))
                .toList();

        ProjectEntity project = new ProjectEntity();
        project.setCode(request.code().trim());
        project.setTitle(request.title().trim());
        project.setDescription(request.description());
        project.setStatus(ProjectStatuses.DRAFT);
        project.setDepartment(department);
        project.setOwnerId(request.ownerId());
        project.setRequestedBudget(request.requestedBudget());
        project.setBusinessCase(normalizeOptionalText(request.businessCase()));
        project.setPlannedStart(request.plannedStart());
        project.setPlannedFinish(request.plannedFinish());
        project.setRiskCategory(normalizeRisk(request.riskCategory()));

        try {
            project = projects.save(project);
            projects.flush();
        } catch (DataIntegrityViolationException ex) {
            if (duplicateProjectCode(ex)) {
                throw new DomainException(HttpStatus.CONFLICT, "DUPLICATE_CODE", "Project code already exists");
            }
            throw ex;
        }
        UUID id = project.getId();

        List<ProjectGoalEntity> links = request.goals().stream()
                .map(input -> {
                    ProjectGoalEntity link = new ProjectGoalEntity();
                    link.setId(new ProjectGoalId(id, input.goalId()));
                    link.setContributionLevel((short) input.level());
                    return link;
                })
                .toList();
        goals.saveAll(links);
        ProjectCardResponse card = queries.get(id);
        ScenarioLog.step(log, "initiative-lifecycle", "register", card.code());
        publish(card, PortfolioEvents.INITIATIVE_REGISTERED, null);
        return card;
    }

    public ProjectCardResponse update(UUID id, UpdateProjectRequest request) {
        validateUpdate(request);
        ProjectEntity project = projects
                .findById(id)
                .orElseThrow(() -> new DomainException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Project not found"));
        if (!UPDATE_FROM.contains(project.getStatus())) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "ILLEGAL_STATUS_TRANSITION",
                    "Project card can be updated only from DRAFT or RETURNED_FOR_REVISION");
        }
        DepartmentEntity department = departments
                .findById(request.departmentId())
                .orElseThrow(() -> badRequest("UNKNOWN_DEPARTMENT", "Department not found"));
        Set<UUID> goalIds = request.goals().stream()
                .map(GoalContributionInput::goalId)
                .collect(Collectors.toCollection(HashSet::new));
        if (goalIds.size() != request.goals().size()) {
            throw badRequest("DUPLICATE_GOAL", "Strategic goals must be unique for a project");
        }
        for (UUID goalId : goalIds) {
            if (strategicGoals.findById(goalId).isEmpty()) {
                throw badRequest("UNKNOWN_STRATEGIC_GOAL", "Strategic goal not found");
            }
        }
        project.setTitle(request.title().trim());
        project.setDescription(normalizeOptionalText(request.description()));
        project.setBusinessCase(normalizeOptionalText(request.businessCase()));
        project.setDepartment(department);
        project.setRequestedBudget(request.requestedBudget());
        project.setPlannedStart(request.plannedStart());
        project.setPlannedFinish(request.plannedFinish());
        project.setRiskCategory(normalizeRisk(request.riskCategory()));
        projects.save(project);
        goals.deleteAll(goals.findByProjectIds(List.of(id)));
        goals.flush();
        List<ProjectGoalEntity> replacements = request.goals().stream()
                .map(input -> {
                    ProjectGoalEntity link = new ProjectGoalEntity();
                    link.setId(new ProjectGoalId(id, input.goalId()));
                    link.setContributionLevel((short) input.level());
                    return link;
                })
                .toList();
        goals.saveAll(replacements);
        return queries.get(id);
    }

    public ProjectCardResponse submit(UUID id) {
        ProjectCardResponse card =
                transition(id, SUBMIT_FROM, ProjectStatuses.SUBMITTED, AuditActions.PROJECT_SUBMITTED, null, project -> project.setSubmittedAt(Instant.now()));
        publish(card, PortfolioEvents.INITIATIVE_SUBMITTED, null);
        return card;
    }

    public ProjectCardResponse startReview(UUID id) {
        ProjectCardResponse card = transition(id, START_REVIEW_FROM, ProjectStatuses.UNDER_REVIEW, AuditActions.PROJECT_REVIEW_STARTED, null, null);
        publish(card, PortfolioEvents.INITIATIVE_REVIEW_STARTED, null);
        return card;
    }

    public ProjectCardResponse completeEvaluation(UUID id) {
        ProjectCardResponse card = transition(id, COMPLETE_EVALUATION_FROM, ProjectStatuses.EVALUATED, AuditActions.PROJECT_EVALUATED, null, null);
        publish(card, PortfolioEvents.INITIATIVE_EVALUATED, null);
        return card;
    }

    public ProjectCardResponse approveForPortfolio(UUID id) {
        ProjectCardResponse card = transition(id, APPROVE_FROM, ProjectStatuses.APPROVED_FOR_PORTFOLIO, AuditActions.PROJECT_APPROVED, null, null);
        publish(card, PortfolioEvents.INITIATIVE_APPROVED, null);
        return card;
    }

    public ProjectCardResponse returnForRevision(UUID id, String reason) {
        String stored = normalizeReason(reason);
        ProjectCardResponse card = transition(
                id,
                RETURN_OR_REJECT_FROM,
                ProjectStatuses.RETURNED_FOR_REVISION,
                AuditActions.PROJECT_RETURNED,
                stored,
                project -> project.setStatusReason(stored));
        publish(card, PortfolioEvents.INITIATIVE_RETURNED, stored);
        return card;
    }

    public ProjectCardResponse reject(UUID id, String reason) {
        String stored = normalizeReason(reason);
        ProjectCardResponse card = transition(
                id,
                RETURN_OR_REJECT_FROM,
                ProjectStatuses.REJECTED,
                AuditActions.PROJECT_REJECTED,
                stored,
                project -> project.setStatusReason(stored));
        publish(card, PortfolioEvents.INITIATIVE_REJECTED, stored);
        return card;
    }

    public ProjectCardResponse archive(UUID id) {
        ProjectCardResponse card =
                transition(id, ARCHIVE_FROM, ProjectStatuses.ARCHIVED, AuditActions.PROJECT_ARCHIVED, null, project -> project.setArchivedAt(Instant.now()));
        publish(card, PortfolioEvents.INITIATIVE_ARCHIVED, null);
        return card;
    }

    public ProjectCardResponse unarchive(UUID id) {
        ProjectCardResponse card = transition(
                id,
                UNARCHIVE_FROM,
                ProjectStatuses.DRAFT,
                AuditActions.PROJECT_UNARCHIVED,
                null,
                project -> project.setArchivedAt(null));
        publish(card, PortfolioEvents.INITIATIVE_UNARCHIVED, null);
        return card;
    }

    private void publish(ProjectCardResponse card, String eventType, String reason) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            events.initiativeChanged(card, eventType, reason);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                events.initiativeChanged(card, eventType, reason);
            }
        });
    }

    private ProjectCardResponse transition(
            UUID id,
            Set<String> allowedFrom,
            String target,
            String action,
            String reason,
            Consumer<ProjectEntity> extra) {
        ProjectEntity project = projects
                .findById(id)
                .orElseThrow(() -> new DomainException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Project not found"));
        if (!allowedFrom.contains(project.getStatus())) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "ILLEGAL_STATUS_TRANSITION",
                    "Cannot change status from " + project.getStatus() + " to " + target);
        }
        String from = project.getStatus();
        project.setStatus(target);
        project.setStatusReason(null);
        if (extra != null) {
            extra.accept(project);
        }
        projects.save(project);
        ScenarioLog.step(log, "initiative-lifecycle", "transition", from + "->" + target + " id=" + id);
        ProjectCardResponse card = queries.get(id);
        audit.record(
                currentActor(),
                action,
                AuditEntities.PROJECT,
                id,
                AuditOutcomes.SUCCESS,
                AuditDetails.statusChange(from, target, card.code(), reason));
        return card;
    }

    private UUID currentActor() {
        try {
            return security.requireUserId();
        } catch (UnauthenticatedException ex) {
            return null;
        }
    }

    private void validateRegister(RegisterProjectRequest request) {
        if (request == null) {
            throw badRequest("BAD_REQUEST", "Request is required");
        }
        String code = requireText(request.code(), "CODE_REQUIRED", "Project code is required");
        if (projects.existsByCode(code)) {
            throw new DomainException(HttpStatus.CONFLICT, "DUPLICATE_CODE", "Project code already exists");
        }
        requireText(request.title(), "TITLE_REQUIRED", "Project title is required");
        if (request.ownerId() == null) {
            throw badRequest("OWNER_REQUIRED", "Owner is required");
        }
        validateBudget(request.requestedBudget());
        if (request.departmentId() == null) {
            throw badRequest("UNKNOWN_DEPARTMENT", "Department is required");
        }
        validateGoals(request.goals());
        validateDates(request.plannedStart(), request.plannedFinish());
        normalizeRisk(request.riskCategory());
        validateCurrency(request.currency());
    }

    private void validateUpdate(UpdateProjectRequest request) {
        if (request == null) {
            throw badRequest("BAD_REQUEST", "Request is required");
        }
        if (request.status() != null) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "ILLEGAL_STATUS_TRANSITION",
                    "Status cannot be edited on the project card");
        }
        requireText(request.title(), "TITLE_REQUIRED", "Project title is required");
        validateBudget(request.requestedBudget());
        if (request.departmentId() == null) {
            throw badRequest("UNKNOWN_DEPARTMENT", "Department is required");
        }
        validateGoals(request.goals());
        validateDates(request.plannedStart(), request.plannedFinish());
        normalizeRisk(request.riskCategory());
        validateCurrency(request.currency());
    }

    private static void validateBudget(BigDecimal requestedBudget) {
        if (requestedBudget == null || requestedBudget.compareTo(BigDecimal.ZERO) < 0) {
            throw badRequest("INVALID_BUDGET", "Requested budget must be greater than or equal to 0");
        }
        if (requestedBudget.stripTrailingZeros().scale() > 4) {
            throw badRequest("INVALID_BUDGET", "Requested budget must have at most 4 decimal places");
        }
    }

    private static void validateGoals(List<GoalContributionInput> goalInputs) {
        if (goalInputs == null || goalInputs.isEmpty()) {
            throw badRequest("GOALS_REQUIRED", "At least one strategic goal is required");
        }
        for (GoalContributionInput goal : goalInputs) {
            if (goal == null || goal.goalId() == null) {
                throw badRequest("UNKNOWN_STRATEGIC_GOAL", "Strategic goal is required");
            }
            if (goal.level() < 1 || goal.level() > 5) {
                throw badRequest("INVALID_CONTRIBUTION_LEVEL", "Contribution level must be between 1 and 5");
            }
        }
    }

    private static void validateDates(LocalDate start, LocalDate finish) {
        if (start != null && finish != null && finish.isBefore(start)) {
            throw badRequest("INVALID_DATES", "Planned finish must be on or after planned start");
        }
    }

    private static String normalizeRisk(String risk) {
        if (risk == null || risk.isBlank()) {
            return null;
        }
        String normalized = risk.trim().toUpperCase(Locale.ROOT);
        if (!ProjectRiskCategories.ALL.contains(normalized)) {
            throw badRequest("INVALID_RISK_CATEGORY", "Risk category must be LOW, MEDIUM, HIGH, or CRITICAL");
        }
        return normalized;
    }

    private static void validateCurrency(String currency) {
        if (currency == null || currency.isBlank()) {
            return;
        }
        if (!ProjectCurrency.CODE.equals(currency.trim().toUpperCase(Locale.ROOT))) {
            throw badRequest("INVALID_CURRENCY", "Only BYN is supported");
        }
    }

    private static String normalizeOptionalText(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String requireText(String value, String code, String message) {
        if (value == null || value.isBlank()) {
            throw badRequest(code, message);
        }
        return value.trim();
    }

    private static String normalizeReason(String reason) {
        if (reason == null || reason.isBlank()) {
            return null;
        }
        return reason.trim();
    }

    private static boolean duplicateProjectCode(DataIntegrityViolationException ex) {
        Throwable current = ex;
        while (current != null) {
            String message = current.getMessage();
            if (message != null && message.contains("uk_projects_code")) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private static DomainException badRequest(String code, String message) {
        return new DomainException(HttpStatus.BAD_REQUEST, code, message);
    }
}
