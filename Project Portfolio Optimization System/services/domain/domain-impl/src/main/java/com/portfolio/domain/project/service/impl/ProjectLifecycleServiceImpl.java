package com.portfolio.domain.project.service.impl;

import com.portfolio.domain.api.project.dto.GoalContributionInput;
import com.portfolio.domain.api.project.dto.ProjectCardResponse;
import com.portfolio.domain.api.project.dto.RegisterProjectRequest;
import com.portfolio.domain.error.DomainException;
import com.portfolio.domain.project.entity.ProjectEntity;
import com.portfolio.domain.project.entity.ProjectGoalEntity;
import com.portfolio.domain.project.entity.ProjectGoalId;
import com.portfolio.domain.project.repository.ProjectGoalRepository;
import com.portfolio.domain.project.repository.ProjectRepository;
import com.portfolio.domain.project.service.ProjectEventPublisher;
import com.portfolio.domain.project.service.ProjectLifecycleService;
import com.portfolio.domain.project.service.ProjectQueryService;
import com.portfolio.domain.project.support.ProjectStatuses;
import com.portfolio.domain.reference.entity.DepartmentEntity;
import com.portfolio.contracts.PortfolioEvents;
import com.portfolio.domain.reference.entity.StrategicGoalEntity;
import com.portfolio.common.security.trace.ScenarioLog;
import com.portfolio.domain.reference.repository.DepartmentRepository;
import com.portfolio.domain.reference.repository.StrategicGoalRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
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

    private final ProjectRepository projects;
    private final ProjectGoalRepository goals;
    private final DepartmentRepository departments;
    private final StrategicGoalRepository strategicGoals;
    private final ProjectQueryService queries;
    private final ProjectEventPublisher events;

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

    public ProjectCardResponse submit(UUID id) {
        ProjectCardResponse card =
                transition(id, SUBMIT_FROM, ProjectStatuses.SUBMITTED, project -> project.setSubmittedAt(Instant.now()));
        publish(card, PortfolioEvents.INITIATIVE_SUBMITTED, null);
        return card;
    }

    public ProjectCardResponse startReview(UUID id) {
        ProjectCardResponse card = transition(id, START_REVIEW_FROM, ProjectStatuses.UNDER_REVIEW, null);
        publish(card, PortfolioEvents.INITIATIVE_REVIEW_STARTED, null);
        return card;
    }

    public ProjectCardResponse completeEvaluation(UUID id) {
        ProjectCardResponse card = transition(id, COMPLETE_EVALUATION_FROM, ProjectStatuses.EVALUATED, null);
        publish(card, PortfolioEvents.INITIATIVE_EVALUATED, null);
        return card;
    }

    public ProjectCardResponse approveForPortfolio(UUID id) {
        ProjectCardResponse card = transition(id, APPROVE_FROM, ProjectStatuses.APPROVED_FOR_PORTFOLIO, null);
        publish(card, PortfolioEvents.INITIATIVE_APPROVED, null);
        return card;
    }

    public ProjectCardResponse returnForRevision(UUID id, String reason) {
        String stored = normalizeReason(reason);
        ProjectCardResponse card = transition(
                id,
                RETURN_OR_REJECT_FROM,
                ProjectStatuses.RETURNED_FOR_REVISION,
                project -> project.setStatusReason(stored));
        publish(card, PortfolioEvents.INITIATIVE_RETURNED, stored);
        return card;
    }

    public ProjectCardResponse reject(UUID id, String reason) {
        String stored = normalizeReason(reason);
        ProjectCardResponse card = transition(
                id, RETURN_OR_REJECT_FROM, ProjectStatuses.REJECTED, project -> project.setStatusReason(stored));
        publish(card, PortfolioEvents.INITIATIVE_REJECTED, stored);
        return card;
    }

    public ProjectCardResponse archive(UUID id) {
        ProjectCardResponse card =
                transition(id, ARCHIVE_FROM, ProjectStatuses.ARCHIVED, project -> project.setArchivedAt(Instant.now()));
        publish(card, PortfolioEvents.INITIATIVE_ARCHIVED, null);
        return card;
    }

    public ProjectCardResponse unarchive(UUID id) {
        ProjectCardResponse card = transition(
                id,
                UNARCHIVE_FROM,
                ProjectStatuses.DRAFT,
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
            UUID id, Set<String> allowedFrom, String target, Consumer<ProjectEntity> extra) {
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
        return queries.get(id);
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
        if (request.requestedBudget() == null || request.requestedBudget().compareTo(BigDecimal.ZERO) < 0) {
            throw badRequest("INVALID_BUDGET", "Requested budget must be greater than or equal to 0");
        }
        if (request.requestedBudget().stripTrailingZeros().scale() > 4) {
            throw badRequest("INVALID_BUDGET", "Requested budget must have at most 4 decimal places");
        }
        if (request.departmentId() == null) {
            throw badRequest("UNKNOWN_DEPARTMENT", "Department is required");
        }
        if (request.goals() == null || request.goals().isEmpty()) {
            throw badRequest("GOALS_REQUIRED", "At least one strategic goal is required");
        }
        for (GoalContributionInput goal : request.goals()) {
            if (goal == null || goal.goalId() == null) {
                throw badRequest("UNKNOWN_STRATEGIC_GOAL", "Strategic goal is required");
            }
            if (goal.level() < 1 || goal.level() > 5) {
                throw badRequest("INVALID_CONTRIBUTION_LEVEL", "Contribution level must be between 1 and 5");
            }
        }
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
