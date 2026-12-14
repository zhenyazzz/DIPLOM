package com.portfolio.domain.reference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.portfolio.domain.api.reference.dto.StrategicGoalCreateRequest;
import com.portfolio.domain.api.reference.dto.StrategicGoalResponse;
import com.portfolio.domain.error.DomainException;
import com.portfolio.domain.reference.entity.StrategicGoalEntity;
import com.portfolio.domain.reference.repository.StrategicGoalRepository;
import com.portfolio.domain.reference.service.impl.StrategicGoalServiceImpl;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class StrategicGoalServiceTest {

    private static final UUID GOAL_ID = UUID.fromString("00000000-0000-4000-8000-000000000201");

    @Mock
    private StrategicGoalRepository goals;

    @InjectMocks
    private StrategicGoalServiceImpl service;

    @Test
    void createDefaultsPriorityAndActive() {
        when(goals.existsByCode("GROWTH")).thenReturn(false);
        when(goals.save(any(StrategicGoalEntity.class))).thenAnswer(invocation -> {
            StrategicGoalEntity entity = invocation.getArgument(0);
            entity.setId(GOAL_ID);
            return entity;
        });

        StrategicGoalResponse created =
                service.create(new StrategicGoalCreateRequest("GROWTH", "Growth", "  ", null, null));

        assertThat(created.id()).isEqualTo(GOAL_ID);
        assertThat(created.priority()).isEqualTo(1);
        assertThat(created.description()).isNull();
        assertThat(created.active()).isTrue();
    }

    @Test
    void createRejectsNonPositivePriority() {
        assertThatThrownBy(() -> service.create(new StrategicGoalCreateRequest("GROWTH", "Growth", null, 0, true)))
                .isInstanceOf(DomainException.class)
                .extracting(ex -> ((DomainException) ex).getCode())
                .isEqualTo("INVALID_REFERENCE");
        verify(goals, never()).save(any());
    }

    @Test
    void deactivateClearsActiveFlag() {
        StrategicGoalEntity entity = goal();
        when(goals.findById(GOAL_ID)).thenReturn(Optional.of(entity));
        when(goals.save(entity)).thenReturn(entity);

        StrategicGoalResponse response = service.deactivate(GOAL_ID);

        assertThat(response.active()).isFalse();
    }

    @Test
    void deleteRejectsWhenProjectsReferenceGoal() {
        when(goals.findById(GOAL_ID)).thenReturn(Optional.of(goal()));
        when(goals.countProjectReferences(GOAL_ID)).thenReturn(1L);

        assertThatThrownBy(() -> service.delete(GOAL_ID))
                .isInstanceOf(DomainException.class)
                .extracting(ex -> ((DomainException) ex).getCode())
                .isEqualTo("REFERENCE_IN_USE");
        verify(goals, never()).delete(any());
    }

    @Test
    void deleteRemovesUnreferencedGoal() {
        StrategicGoalEntity entity = goal();
        when(goals.findById(GOAL_ID)).thenReturn(Optional.of(entity));
        when(goals.countProjectReferences(GOAL_ID)).thenReturn(0L);

        service.delete(GOAL_ID);

        verify(goals).delete(entity);
        verify(goals).flush();
    }

    @Test
    void missingGoalIsNotFound() {
        when(goals.findById(GOAL_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(GOAL_ID))
                .isInstanceOf(DomainException.class)
                .extracting(ex -> ((DomainException) ex).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    private static StrategicGoalEntity goal() {
        StrategicGoalEntity entity = new StrategicGoalEntity();
        entity.setId(GOAL_ID);
        entity.setCode("ALIGN");
        entity.setName("Align");
        entity.setPriority(1);
        entity.setActive(true);
        return entity;
    }
}
