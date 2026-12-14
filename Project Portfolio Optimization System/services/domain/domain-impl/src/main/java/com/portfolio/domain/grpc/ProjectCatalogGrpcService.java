package com.portfolio.domain.grpc;

import com.portfolio.contracts.domain.Department;
import com.portfolio.contracts.domain.DepartmentBudget;
import com.portfolio.contracts.domain.GoalContribution;
import com.portfolio.contracts.domain.ProjectCatalogServiceGrpc;
import com.portfolio.contracts.domain.ProjectFilter;
import com.portfolio.contracts.domain.ProjectGoal;
import com.portfolio.contracts.domain.ProjectId;
import com.portfolio.contracts.domain.ProjectList;
import com.portfolio.contracts.domain.ProjectStats;
import com.portfolio.contracts.domain.ProjectView;
import com.portfolio.contracts.domain.RegisterInitiativeRequest;
import com.portfolio.contracts.domain.StatusCount;
import com.portfolio.contracts.domain.StatusReason;
import com.portfolio.domain.api.project.dto.DepartmentBudgetStatResponse;
import com.portfolio.domain.api.project.dto.GoalContributionInput;
import com.portfolio.domain.api.project.dto.ProjectCardResponse;
import com.portfolio.domain.api.project.dto.ProjectListQuery;
import com.portfolio.domain.api.project.dto.ProjectRegistryStatsResponse;
import com.portfolio.domain.api.project.dto.RegisterProjectRequest;
import com.portfolio.domain.api.project.dto.StatusCountResponse;
import com.portfolio.domain.error.DomainException;
import com.portfolio.domain.project.service.ProjectLifecycleService;
import com.portfolio.domain.project.service.ProjectQueryService;
import com.portfolio.domain.reference.repository.DepartmentRepository;
import com.portfolio.domain.reference.repository.StrategicGoalRepository;
import com.portfolio.domain.reference.entity.DepartmentEntity;
import com.portfolio.domain.reference.entity.StrategicGoalEntity;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ProjectCatalogGrpcService extends ProjectCatalogServiceGrpc.ProjectCatalogServiceImplBase {

    private final ProjectQueryService queries;
    private final ProjectLifecycleService lifecycle;
    private final DepartmentRepository departments;
    private final StrategicGoalRepository goals;

    @Override
    public void getProject(ProjectId request, StreamObserver<ProjectView> responseObserver) {
        reply(responseObserver, () -> view(queries.get(uuid(request.getId()))));
    }

    @Override
    public void listProjects(ProjectFilter request, StreamObserver<ProjectList> responseObserver) {
        reply(responseObserver, () -> {
            ProjectList.Builder list = ProjectList.newBuilder();
            queries.list(query(request)).forEach(card -> list.addProjects(view(card)));
            return list.build();
        });
    }

    @Override
    public void stats(ProjectFilter request, StreamObserver<ProjectStats> responseObserver) {
        reply(responseObserver, () -> stats(queries.stats(query(request))));
    }

    @Override
    public void registerInitiative(RegisterInitiativeRequest request, StreamObserver<ProjectView> responseObserver) {
        reply(responseObserver, () -> view(lifecycle.register(register(request))));
    }

    @Override
    public void submit(ProjectId request, StreamObserver<ProjectView> responseObserver) {
        reply(responseObserver, () -> view(lifecycle.submit(uuid(request.getId()))));
    }

    @Override
    public void startReview(ProjectId request, StreamObserver<ProjectView> responseObserver) {
        reply(responseObserver, () -> view(lifecycle.startReview(uuid(request.getId()))));
    }

    @Override
    public void completeEvaluation(ProjectId request, StreamObserver<ProjectView> responseObserver) {
        reply(responseObserver, () -> view(lifecycle.completeEvaluation(uuid(request.getId()))));
    }

    @Override
    public void approve(ProjectId request, StreamObserver<ProjectView> responseObserver) {
        reply(responseObserver, () -> view(lifecycle.approveForPortfolio(uuid(request.getId()))));
    }

    @Override
    public void returnForRevision(StatusReason request, StreamObserver<ProjectView> responseObserver) {
        reply(responseObserver, () -> view(lifecycle.returnForRevision(uuid(request.getId()), blankToNull(request.getReason()))));
    }

    @Override
    public void reject(StatusReason request, StreamObserver<ProjectView> responseObserver) {
        reply(responseObserver, () -> view(lifecycle.reject(uuid(request.getId()), blankToNull(request.getReason()))));
    }

    @Override
    public void archive(ProjectId request, StreamObserver<ProjectView> responseObserver) {
        reply(responseObserver, () -> view(lifecycle.archive(uuid(request.getId()))));
    }

    @Override
    public void unarchive(ProjectId request, StreamObserver<ProjectView> responseObserver) {
        reply(responseObserver, () -> view(lifecycle.unarchive(uuid(request.getId()))));
    }

    private RegisterProjectRequest register(RegisterInitiativeRequest request) {
        DepartmentEntity department = departments
                .findByCode(request.getDepartmentCode().trim())
                .orElseThrow(() -> new DomainException(HttpStatus.BAD_REQUEST, "UNKNOWN_DEPARTMENT", "Department not found"));
        List<GoalContributionInput> contributions = new ArrayList<>();
        for (GoalContribution goal : request.getGoalsList()) {
            StrategicGoalEntity entity = goals.findByCodeIgnoreCase(goal.getGoalCode())
                    .orElseThrow(() -> new DomainException(
                            HttpStatus.BAD_REQUEST, "UNKNOWN_STRATEGIC_GOAL", "Strategic goal not found"));
            contributions.add(new GoalContributionInput(entity.getId(), goal.getLevel()));
        }
        return new RegisterProjectRequest(
                request.getCode(),
                request.getTitle(),
                blankToNull(request.getDescription()),
                department.getId(),
                uuid(request.getOwnerId()),
                money(request.getRequestedBudget(), true),
                contributions,
                blankToNull(request.getBusinessCase()),
                date(request.getPlannedStart()),
                date(request.getPlannedFinish()),
                blankToNull(request.getRiskCategory()),
                blankToNull(request.getCurrency()));
    }

    private static ProjectListQuery query(ProjectFilter filter) {
        return new ProjectListQuery(
                blankToNull(filter.getStatus()),
                filter.getStatusesList().stream().filter(status -> !status.isBlank()).toList(),
                blankToNull(filter.getDepartmentCode()),
                money(filter.getMinBudget(), false),
                money(filter.getMaxBudget(), false),
                blankToNull(filter.getGoalCode()),
                filter.getExcludeArchived(),
                null,
                null,
                null,
                null,
                null);
    }

    private static ProjectView view(ProjectCardResponse card) {
        ProjectView.Builder view = ProjectView.newBuilder()
                .setId(card.id().toString())
                .setCode(card.code())
                .setTitle(card.title())
                .setDescription(card.description() == null ? "" : card.description())
                .setStatus(card.status())
                .setRequestedBudget(card.requestedBudget().toPlainString())
                .setOwnerId(card.ownerId().toString())
                .setStatusReason(card.statusReason() == null ? "" : card.statusReason())
                .setBusinessCase(card.businessCase() == null ? "" : card.businessCase())
                .setPlannedStart(card.plannedStart() == null ? "" : card.plannedStart().toString())
                .setPlannedFinish(card.plannedFinish() == null ? "" : card.plannedFinish().toString())
                .setRiskCategory(card.riskCategory() == null ? "" : card.riskCategory())
                .setCurrency(card.currency() == null ? "" : card.currency())
                .setDepartment(Department.newBuilder()
                        .setId(card.department().id().toString())
                        .setCode(card.department().code())
                        .setName(card.department().name())
                        .build());
        card.goals().forEach(goal -> view.addGoals(ProjectGoal.newBuilder()
                .setGoalId(goal.goal().id().toString())
                .setGoalCode(goal.goal().code())
                .setGoalName(goal.goal().name())
                .setLevel(goal.level())
                .build()));
        return view.build();
    }

    private static ProjectStats stats(ProjectRegistryStatsResponse stats) {
        ProjectStats.Builder response = ProjectStats.newBuilder()
                .setTotalCount(stats.totalCount())
                .setTotalRequestedBudget(stats.totalRequestedBudget().toPlainString());
        for (StatusCountResponse count : stats.byStatus()) {
            response.addByStatus(StatusCount.newBuilder()
                    .setStatus(count.status())
                    .setCount(count.count())
                    .build());
        }
        for (DepartmentBudgetStatResponse budget : stats.budgetByDepartment()) {
            response.addBudgets(DepartmentBudget.newBuilder()
                    .setDepartmentCode(budget.departmentCode())
                    .setTotalRequestedBudget(budget.totalRequestedBudget().toPlainString())
                    .build());
        }
        return response.build();
    }

    private static <T> void reply(StreamObserver<T> observer, Supplier<T> body) {
        try {
            observer.onNext(body.get());
            observer.onCompleted();
        } catch (DomainException ex) {
            observer.onError(status(ex));
        } catch (StatusRuntimeException ex) {
            observer.onError(ex);
        } catch (IllegalArgumentException ex) {
            observer.onError(Status.INVALID_ARGUMENT.withDescription("BAD_REQUEST: " + ex.getMessage()).asRuntimeException());
        } catch (Exception ex) {
            observer.onError(Status.INTERNAL
                    .withDescription("INTERNAL_ERROR: Unexpected server error")
                    .withCause(ex)
                    .asRuntimeException());
        }
    }

    private static StatusRuntimeException status(DomainException ex) {
        Status.Code code = switch (ex.getStatus()) {
            case NOT_FOUND -> Status.Code.NOT_FOUND;
            case CONFLICT -> Status.Code.ALREADY_EXISTS;
            case BAD_REQUEST -> "ILLEGAL_STATUS_TRANSITION".equals(ex.getCode())
                    ? Status.Code.FAILED_PRECONDITION
                    : Status.Code.INVALID_ARGUMENT;
            default -> Status.Code.INTERNAL;
        };
        return Status.fromCode(code).withDescription(ex.getCode() + ": " + ex.getMessage()).asRuntimeException();
    }

    private static UUID uuid(String raw) {
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw new IllegalArgumentException("Identifier is not a UUID");
        }
    }

    private static BigDecimal money(String raw, boolean required) {
        if (raw == null || raw.isBlank()) {
            if (required) {
                throw new DomainException(HttpStatus.BAD_REQUEST, "INVALID_BUDGET", "Requested budget is required");
            }
            return null;
        }
        try {
            return new BigDecimal(raw.trim());
        } catch (NumberFormatException ex) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "INVALID_BUDGET", "Budget is not a decimal");
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private static LocalDate date(String raw) {
        String value = blankToNull(raw);
        if (value == null) {
            return null;
        }
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException ex) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "INVALID_DATE", "Date must be ISO-8601");
        }
    }
}
