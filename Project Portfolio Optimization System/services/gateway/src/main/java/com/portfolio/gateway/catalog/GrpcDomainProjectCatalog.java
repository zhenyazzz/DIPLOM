package com.portfolio.gateway.catalog;

import com.portfolio.contracts.domain.GoalContribution;
import com.portfolio.contracts.domain.ProjectCatalogServiceGrpc;
import com.portfolio.contracts.domain.ProjectFilter;
import com.portfolio.contracts.domain.ProjectId;
import com.portfolio.contracts.domain.ProjectStats;
import com.portfolio.contracts.domain.ProjectView;
import com.portfolio.contracts.domain.RegisterInitiativeRequest;
import com.portfolio.contracts.domain.StatusReason;
import com.portfolio.gateway.catalog.command.RegisterInitiativeCommand;
import com.portfolio.gateway.catalog.exception.CatalogValidationException;
import com.portfolio.gateway.catalog.exception.ConflictException;
import com.portfolio.gateway.catalog.exception.IllegalStatusTransitionException;
import com.portfolio.gateway.catalog.exception.ProjectNotFoundException;
import com.portfolio.gateway.catalog.model.DepartmentBudgetStat;
import com.portfolio.gateway.catalog.model.DepartmentCard;
import com.portfolio.gateway.catalog.model.GoalContributionCard;
import com.portfolio.gateway.catalog.model.ProjectRegistryStats;
import com.portfolio.gateway.catalog.model.ProjectSnapshot;
import com.portfolio.gateway.catalog.model.ProjectStatus;
import com.portfolio.gateway.catalog.model.StatusCount;
import com.portfolio.gateway.catalog.model.StrategicGoalCard;
import com.portfolio.contracts.support.GrpcErrors;
import com.portfolio.contracts.support.GrpcRetry;
import com.portfolio.gateway.catalog.exception.UpstreamUnavailableException;
import com.portfolio.gateway.catalog.port.DomainProjectCatalog;
import io.grpc.StatusRuntimeException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("!test")
@RequiredArgsConstructor
public class GrpcDomainProjectCatalog implements DomainProjectCatalog {

    private final ProjectCatalogServiceGrpc.ProjectCatalogServiceBlockingStub catalog;

    @Override
    public Optional<ProjectSnapshot> findById(UUID id) {
        try {
            return GrpcRetry.call(() -> Optional.of(snapshot(stub().getProject(id(id)))));
        } catch (StatusRuntimeException ex) {
            if (ex.getStatus().getCode() == io.grpc.Status.Code.NOT_FOUND) {
                return Optional.empty();
            }
            throw failure(ex);
        }
    }

    @Override
    public List<ProjectSnapshot> findAll(com.portfolio.gateway.catalog.query.ProjectFilter filter) {
        return invoke(() -> stub().listProjects(filter(filter)).getProjectsList().stream()
                .map(GrpcDomainProjectCatalog::snapshot)
                .toList());
    }

    @Override
    public ProjectSnapshot register(RegisterInitiativeCommand command) {
        RegisterInitiativeRequest.Builder request = RegisterInitiativeRequest.newBuilder()
                .setCode(text(command.code()))
                .setTitle(text(command.title()))
                .setDescription(text(command.description()))
                .setDepartmentCode(text(command.departmentCode()))
                .setOwnerId(text(command.ownerId()))
                .setRequestedBudget(text(command.requestedBudget()))
                .setBusinessCase(text(command.businessCase()))
                .setPlannedStart(text(command.plannedStart()))
                .setPlannedFinish(text(command.plannedFinish()))
                .setRiskCategory(text(command.riskCategory()))
                .setCurrency(text(command.currency()));
        if (command.goals() != null) {
            command.goals().forEach(goal -> request.addGoals(GoalContribution.newBuilder()
                    .setGoalCode(text(goal.goalCode()))
                    .setLevel(goal.level())
                    .build()));
        }
        return invoke(() -> snapshot(stub().registerInitiative(request.build())));
    }

    @Override
    public ProjectSnapshot submit(UUID id) {
        return invoke(() -> snapshot(stub().submit(id(id))));
    }

    @Override
    public ProjectSnapshot startReview(UUID id) {
        return invoke(() -> snapshot(stub().startReview(id(id))));
    }

    @Override
    public ProjectSnapshot completeEvaluation(UUID id) {
        return invoke(() -> snapshot(stub().completeEvaluation(id(id))));
    }

    @Override
    public ProjectSnapshot approve(UUID id) {
        return invoke(() -> snapshot(stub().approve(id(id))));
    }

    @Override
    public ProjectSnapshot returnForRevision(UUID id, String reason) {
        return invoke(() -> snapshot(stub().returnForRevision(reason(id, reason))));
    }

    @Override
    public ProjectSnapshot reject(UUID id, String reason) {
        return invoke(() -> snapshot(stub().reject(reason(id, reason))));
    }

    @Override
    public ProjectSnapshot archive(UUID id) {
        return invoke(() -> snapshot(stub().archive(id(id))));
    }

    @Override
    public ProjectSnapshot unarchive(UUID id) {
        return invoke(() -> snapshot(stub().unarchive(id(id))));
    }

    @Override
    public ProjectRegistryStats stats(com.portfolio.gateway.catalog.query.ProjectFilter filter) {
        return invoke(() -> {
            ProjectStats stats = stub().stats(filter(filter));
            return new ProjectRegistryStats(
                    Math.toIntExact(stats.getTotalCount()),
                    stats.getByStatusList().stream()
                            .map(count -> new StatusCount(
                                    ProjectStatus.valueOf(count.getStatus()), Math.toIntExact(count.getCount())))
                            .toList(),
                    stats.getTotalRequestedBudget(),
                    stats.getBudgetsList().stream()
                            .map(budget -> new DepartmentBudgetStat(
                                    budget.getDepartmentCode(), budget.getTotalRequestedBudget()))
                            .toList());
        });
    }

    private <T> T invoke(java.util.function.Supplier<T> call) {
        try {
            return GrpcRetry.call(call);
        } catch (StatusRuntimeException ex) {
            throw failure(ex);
        }
    }

    private ProjectCatalogServiceGrpc.ProjectCatalogServiceBlockingStub stub() {
        return catalog.withDeadlineAfter(5, TimeUnit.SECONDS);
    }

    private static ProjectId id(UUID id) {
        return ProjectId.newBuilder().setId(id.toString()).build();
    }

    private static StatusReason reason(UUID id, String reason) {
        return StatusReason.newBuilder().setId(id.toString()).setReason(text(reason)).build();
    }

    private static ProjectFilter filter(com.portfolio.gateway.catalog.query.ProjectFilter filter) {
        ProjectFilter.Builder builder = ProjectFilter.newBuilder();
        if (filter == null) {
            return builder.setExcludeArchived(true).build();
        }
        if (filter.status() != null) {
            builder.setStatus(filter.status().name());
        }
        if (filter.statuses() != null) {
            filter.statuses().forEach(status -> builder.addStatuses(status.name()));
        }
        builder.setDepartmentCode(text(filter.departmentCode()));
        builder.setMinBudget(text(filter.minBudget()));
        builder.setMaxBudget(text(filter.maxBudget()));
        builder.setGoalCode(text(filter.goalCode()));
        builder.setExcludeArchived(filter.excludeArchived() == null || filter.excludeArchived());
        return builder.build();
    }

    private static ProjectSnapshot snapshot(ProjectView view) {
        return new ProjectSnapshot(
                UUID.fromString(view.getId()),
                view.getCode(),
                view.getTitle(),
                view.getDescription().isBlank() ? null : view.getDescription(),
                ProjectStatus.valueOf(view.getStatus()),
                view.getRequestedBudget(),
                new DepartmentCard(
                        UUID.fromString(view.getDepartment().getId()),
                        view.getDepartment().getCode(),
                        view.getDepartment().getName()),
                UUID.fromString(view.getOwnerId()),
                view.getGoalsList().stream()
                        .map(goal -> new GoalContributionCard(
                                new StrategicGoalCard(
                                        UUID.fromString(goal.getGoalId()), goal.getGoalCode(), goal.getGoalName()),
                                goal.getLevel()))
                        .toList(),
                view.getStatusReason().isBlank() ? null : view.getStatusReason(),
                view.getBusinessCase().isBlank() ? null : view.getBusinessCase(),
                view.getPlannedStart().isBlank() ? null : view.getPlannedStart(),
                view.getPlannedFinish().isBlank() ? null : view.getPlannedFinish(),
                view.getRiskCategory().isBlank() ? null : view.getRiskCategory(),
                view.getCurrency().isBlank() ? null : view.getCurrency());
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }

    private static RuntimeException failure(StatusRuntimeException ex) {
        String description = GrpcErrors.description(ex);
        int colon = description.indexOf(':');
        String code = colon > 0 ? description.substring(0, colon).trim() : "";
        String message = colon >= 0 ? description.substring(colon + 1).trim() : description;
        if (message.isBlank()) {
            message = "Domain call failed";
        }
        return switch (ex.getStatus().getCode()) {
            case NOT_FOUND -> new ProjectNotFoundException(message);
            case ALREADY_EXISTS -> new ConflictException(message);
            case FAILED_PRECONDITION -> new IllegalStatusTransitionException(message);
            case DEADLINE_EXCEEDED -> new UpstreamUnavailableException("UPSTREAM_TIMEOUT", message);
            case UNAVAILABLE, RESOURCE_EXHAUSTED ->
                    new UpstreamUnavailableException("UPSTREAM_UNAVAILABLE", message);
            case INTERNAL -> new CatalogValidationException(
                    code.isBlank() ? "INTERNAL_ERROR: " + message : code + ": " + message);
            default -> new CatalogValidationException(
                    code.isBlank() ? message : code + ": " + message);
        };
    }
}
