package com.portfolio.domain.project;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.portfolio.domain.api.project.dto.DepartmentSummaryResponse;
import com.portfolio.domain.api.project.dto.GoalContributionInput;
import com.portfolio.domain.api.project.dto.ProjectCardResponse;
import com.portfolio.domain.api.project.dto.RegisterProjectRequest;
import com.portfolio.domain.error.DomainException;
import com.portfolio.domain.project.entity.ProjectEntity;
import com.portfolio.domain.project.repository.ProjectGoalRepository;
import com.portfolio.domain.project.repository.ProjectRepository;
import com.portfolio.domain.project.service.ProjectEventPublisher;
import com.portfolio.domain.project.service.ProjectQueryService;
import com.portfolio.domain.project.service.impl.ProjectLifecycleServiceImpl;
import com.portfolio.domain.project.support.ProjectStatuses;
import com.portfolio.domain.reference.entity.DepartmentEntity;
import com.portfolio.domain.reference.entity.StrategicGoalEntity;
import com.portfolio.domain.reference.repository.DepartmentRepository;
import com.portfolio.domain.reference.repository.StrategicGoalRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class ProjectRegistrationRulesTaskTest {

    private static final UUID PROJECT_ID = UUID.fromString("00000000-0000-4000-8000-000000000601");
    private static final UUID DEPARTMENT_ID = UUID.fromString("00000000-0000-4000-8000-000000000101");
    private static final UUID GOAL_ID = UUID.fromString("00000000-0000-4000-8000-000000000201");
    private static final UUID OWNER_ID = UUID.fromString("00000000-0000-4000-8000-000000000001");

    @Mock
    private ProjectRepository projects;

    @Mock
    private ProjectGoalRepository goals;

    @Mock
    private DepartmentRepository departments;

    @Mock
    private StrategicGoalRepository strategicGoals;

    @Mock
    private ProjectQueryService queries;

    @Mock
    private ProjectEventPublisher events;

    @InjectMocks
    private ProjectLifecycleServiceImpl service;

    @Test
    void registerRejectsBudgetScaleAboveFour() {
        when(projects.existsByCode("PRJ-SCALE")).thenReturn(false);
        allowRegisterToReachPersistence();

        RegisterProjectRequest request = registerRequest("PRJ-SCALE", new BigDecimal("1.12345"));

        assertThatThrownBy(() -> service.register(request))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException error = (DomainException) ex;
                    assertThat(error.getCode()).isEqualTo("INVALID_BUDGET");
                    assertThat(error.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                });
        verify(projects, never()).save(any(ProjectEntity.class));
    }

    @Test
    void registerAcceptsTrailingZerosWithinScaleFour() {
        when(projects.existsByCode("PRJ-TRAIL")).thenReturn(false);
        allowRegisterToReachPersistence();

        RegisterProjectRequest request = registerRequest("PRJ-TRAIL", new BigDecimal("10.10000"));

        service.register(request);

        ArgumentCaptor<ProjectEntity> captor = ArgumentCaptor.forClass(ProjectEntity.class);
        verify(projects).save(captor.capture());
        BigDecimal savedBudget = captor.getValue().getRequestedBudget();
        assertThat(savedBudget.compareTo(new BigDecimal("10.1"))).isZero();
    }

    @Test
    void registerMapsUniqueCodeIntegrityViolationToDuplicateCode() {
        when(projects.existsByCode("PRJ-RACE")).thenReturn(false);
        when(departments.findById(DEPARTMENT_ID)).thenReturn(Optional.of(department()));
        when(strategicGoals.findById(GOAL_ID)).thenReturn(Optional.of(goal()));
        when(projects.save(any(ProjectEntity.class)))
                .thenThrow(new DataIntegrityViolationException("uk_projects_code"));

        RegisterProjectRequest request = registerRequest("PRJ-RACE", new BigDecimal("10"));

        assertThatThrownBy(() -> service.register(request))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException error = (DomainException) ex;
                    assertThat(error.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(error.getCode()).isEqualTo("DUPLICATE_CODE");
                });
    }

    @Test
    void returnForRevisionPersistsStatusReason() {
        ProjectEntity project = project(ProjectStatuses.SUBMITTED);
        when(projects.findById(PROJECT_ID)).thenReturn(Optional.of(project));
        when(projects.save(any(ProjectEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(queries.get(PROJECT_ID)).thenReturn(card(ProjectStatuses.RETURNED_FOR_REVISION));

        service.returnForRevision(PROJECT_ID, "need details");

        ArgumentCaptor<ProjectEntity> captor = ArgumentCaptor.forClass(ProjectEntity.class);
        verify(projects).save(captor.capture());
        ProjectEntity saved = captor.getValue();
        assertThat(saved.getStatus()).isEqualTo(ProjectStatuses.RETURNED_FOR_REVISION);
        assertThat(saved).extracting("statusReason").isEqualTo("need details");
    }

    @Test
    void rejectPersistsStatusReason() {
        ProjectEntity project = project(ProjectStatuses.SUBMITTED);
        when(projects.findById(PROJECT_ID)).thenReturn(Optional.of(project));
        when(projects.save(any(ProjectEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(queries.get(PROJECT_ID)).thenReturn(card(ProjectStatuses.REJECTED));

        service.reject(PROJECT_ID, "out of scope");

        ArgumentCaptor<ProjectEntity> captor = ArgumentCaptor.forClass(ProjectEntity.class);
        verify(projects).save(captor.capture());
        ProjectEntity saved = captor.getValue();
        assertThat(saved.getStatus()).isEqualTo(ProjectStatuses.REJECTED);
        assertThat(saved).extracting("statusReason").isEqualTo("out of scope");
    }

    @Test
    void blankReasonIsStoredAsNull() {
        ProjectEntity project = project(ProjectStatuses.SUBMITTED);
        when(projects.findById(PROJECT_ID)).thenReturn(Optional.of(project));
        when(projects.save(any(ProjectEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(queries.get(PROJECT_ID)).thenReturn(card(ProjectStatuses.RETURNED_FOR_REVISION));

        service.returnForRevision(PROJECT_ID, "  ");

        ArgumentCaptor<ProjectEntity> captor = ArgumentCaptor.forClass(ProjectEntity.class);
        verify(projects).save(captor.capture());
        ProjectEntity saved = captor.getValue();
        assertThat(saved.getStatus()).isEqualTo(ProjectStatuses.RETURNED_FOR_REVISION);
        assertThat(saved).extracting("statusReason").isNull();
    }

    @Test
    void laterTransitionClearsStatusReason() {
        ProjectEntity project = project(ProjectStatuses.SUBMITTED);
        when(projects.findById(PROJECT_ID)).thenReturn(Optional.of(project));
        when(projects.save(any(ProjectEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(queries.get(PROJECT_ID)).thenReturn(card(ProjectStatuses.SUBMITTED));

        service.returnForRevision(PROJECT_ID, "need details");
        service.submit(PROJECT_ID);

        ArgumentCaptor<ProjectEntity> captor = ArgumentCaptor.forClass(ProjectEntity.class);
        verify(projects, times(2)).save(captor.capture());
        ProjectEntity submitted = captor.getAllValues().get(1);
        assertThat(submitted.getStatus()).isEqualTo(ProjectStatuses.SUBMITTED);
        assertThat(submitted).extracting("statusReason").isNull();
    }

    private void allowRegisterToReachPersistence() {
        lenient().when(departments.findById(DEPARTMENT_ID)).thenReturn(Optional.of(department()));
        lenient().when(strategicGoals.findById(GOAL_ID)).thenReturn(Optional.of(goal()));
        lenient().when(projects.save(any(ProjectEntity.class))).thenAnswer(invocation -> {
            ProjectEntity entity = invocation.getArgument(0);
            if (entity.getId() == null) {
                entity.setId(UUID.randomUUID());
            }
            return entity;
        });
        lenient().when(queries.get(any(UUID.class))).thenReturn(card(ProjectStatuses.DRAFT));
    }

    private static RegisterProjectRequest registerRequest(String code, BigDecimal requestedBudget) {
        return new RegisterProjectRequest(
                code,
                "New portal",
                null,
                DEPARTMENT_ID,
                OWNER_ID,
                requestedBudget,
                List.of(new GoalContributionInput(GOAL_ID, 3)),
                null,
                null,
                null,
                null,
                null);
    }

    private static ProjectEntity project(String status) {
        ProjectEntity project = new ProjectEntity();
        project.setId(PROJECT_ID);
        project.setCode("PRJ-PORTAL");
        project.setTitle("Портал самообслуживания");
        project.setStatus(status);
        project.setDepartment(department());
        project.setOwnerId(OWNER_ID);
        project.setRequestedBudget(new BigDecimal("1200000.0000"));
        project.setVersion(0L);
        return project;
    }

    private static DepartmentEntity department() {
        DepartmentEntity department = new DepartmentEntity();
        department.setId(DEPARTMENT_ID);
        department.setCode("IT");
        department.setName("Информационные технологии");
        return department;
    }

    private static StrategicGoalEntity goal() {
        StrategicGoalEntity goal = new StrategicGoalEntity();
        goal.setId(GOAL_ID);
        goal.setCode("ALIGN");
        goal.setName("Стратегическое соответствие");
        return goal;
    }

    private static ProjectCardResponse card(String status) {
        return new ProjectCardResponse(
                PROJECT_ID,
                "PRJ-PORTAL",
                "Портал самообслуживания",
                null,
                status,
                new BigDecimal("1200000.0000"),
                new DepartmentSummaryResponse(DEPARTMENT_ID, "IT", "Информационные технологии"),
                OWNER_ID,
                List.of(),
                null,
                null,
                null,
                null,
                null,
                null);
    }
}
