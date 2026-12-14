package com.portfolio.domain.reference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.portfolio.domain.api.reference.dto.DepartmentCreateRequest;
import com.portfolio.domain.api.reference.dto.DepartmentResponse;
import com.portfolio.domain.api.reference.dto.DepartmentUpdateRequest;
import com.portfolio.domain.error.DomainException;
import com.portfolio.domain.reference.entity.DepartmentEntity;
import com.portfolio.domain.reference.repository.DepartmentRepository;
import com.portfolio.domain.reference.service.impl.DepartmentServiceImpl;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class DepartmentServiceTest {

    private static final UUID DEPARTMENT_ID = UUID.fromString("00000000-0000-4000-8000-000000000101");
    private static final UUID OTHER_ID = UUID.fromString("00000000-0000-4000-8000-000000000102");

    @Mock
    private DepartmentRepository departments;

    @InjectMocks
    private DepartmentServiceImpl service;

    @Test
    void createTrimsCodeAndDefaultsActive() {
        when(departments.existsByCode("IT")).thenReturn(false);
        when(departments.save(any(DepartmentEntity.class))).thenAnswer(invocation -> {
            DepartmentEntity entity = invocation.getArgument(0);
            entity.setId(DEPARTMENT_ID);
            return entity;
        });

        DepartmentResponse created = service.create(new DepartmentCreateRequest("  IT  ", " IT ", null, null));

        assertThat(created.id()).isEqualTo(DEPARTMENT_ID);
        assertThat(created.code()).isEqualTo("IT");
        assertThat(created.name()).isEqualTo("IT");
        assertThat(created.active()).isTrue();
        verify(departments).flush();
    }

    @Test
    void createRejectsDuplicateCode() {
        when(departments.existsByCode("IT")).thenReturn(true);

        assertThatThrownBy(() -> service.create(new DepartmentCreateRequest("IT", "Info", null, true)))
                .isInstanceOf(DomainException.class)
                .extracting(ex -> ((DomainException) ex).getCode())
                .isEqualTo("DUPLICATE_CODE");
        verify(departments, never()).save(any());
    }

    @Test
    void createMapsUniqueViolationToConflict() {
        when(departments.existsByCode("IT")).thenReturn(false);
        when(departments.save(any(DepartmentEntity.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate key value violates unique constraint"));

        assertThatThrownBy(() -> service.create(new DepartmentCreateRequest("IT", "Info", null, true)))
                .isInstanceOf(DomainException.class)
                .extracting(ex -> ((DomainException) ex).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void createRejectsUnknownParent() {
        when(departments.existsByCode("SUB")).thenReturn(false);
        when(departments.findById(OTHER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(new DepartmentCreateRequest("SUB", "Sub", OTHER_ID, true)))
                .isInstanceOf(DomainException.class)
                .extracting(ex -> ((DomainException) ex).getCode())
                .isEqualTo("UNKNOWN_DEPARTMENT");
    }

    @Test
    void updateRejectsParentCycle() {
        DepartmentEntity self = department(DEPARTMENT_ID, null);
        DepartmentEntity child = department(OTHER_ID, DEPARTMENT_ID);
        when(departments.findById(DEPARTMENT_ID)).thenReturn(Optional.of(self));
        when(departments.findById(OTHER_ID)).thenReturn(Optional.of(child));

        assertThatThrownBy(() -> service.update(
                        DEPARTMENT_ID, new DepartmentUpdateRequest("IT", "Info", OTHER_ID, true)))
                .isInstanceOf(DomainException.class)
                .extracting(ex -> ((DomainException) ex).getCode())
                .isEqualTo("PARENT_CYCLE");
    }

    @Test
    void deactivateClearsActiveFlag() {
        DepartmentEntity entity = department(DEPARTMENT_ID, null);
        when(departments.findById(DEPARTMENT_ID)).thenReturn(Optional.of(entity));
        when(departments.save(entity)).thenReturn(entity);

        DepartmentResponse response = service.deactivate(DEPARTMENT_ID);

        assertThat(response.active()).isFalse();
        assertThat(entity.isActive()).isFalse();
    }

    @Test
    void deleteRejectsWhenProjectsReferenceDepartment() {
        when(departments.findById(DEPARTMENT_ID)).thenReturn(Optional.of(department(DEPARTMENT_ID, null)));
        when(departments.countProjectReferences(DEPARTMENT_ID)).thenReturn(2L);

        assertThatThrownBy(() -> service.delete(DEPARTMENT_ID))
                .isInstanceOf(DomainException.class)
                .extracting(ex -> ((DomainException) ex).getCode())
                .isEqualTo("REFERENCE_IN_USE");
        verify(departments, never()).delete(any());
    }

    @Test
    void deleteRejectsWhenChildDepartmentExists() {
        when(departments.findById(DEPARTMENT_ID)).thenReturn(Optional.of(department(DEPARTMENT_ID, null)));
        when(departments.countProjectReferences(DEPARTMENT_ID)).thenReturn(0L);
        when(departments.existsByParentId(DEPARTMENT_ID)).thenReturn(true);

        assertThatThrownBy(() -> service.delete(DEPARTMENT_ID))
                .isInstanceOf(DomainException.class)
                .extracting(ex -> ((DomainException) ex).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        verify(departments, never()).delete(any());
    }

    @Test
    void deleteRemovesUnreferencedDepartment() {
        DepartmentEntity entity = department(DEPARTMENT_ID, null);
        when(departments.findById(DEPARTMENT_ID)).thenReturn(Optional.of(entity));
        when(departments.countProjectReferences(DEPARTMENT_ID)).thenReturn(0L);
        when(departments.existsByParentId(DEPARTMENT_ID)).thenReturn(false);

        service.delete(DEPARTMENT_ID);

        verify(departments).delete(entity);
        verify(departments).flush();
    }

    @Test
    void getMissingDepartmentIsNotFound() {
        when(departments.findById(DEPARTMENT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(DEPARTMENT_ID))
                .isInstanceOf(DomainException.class)
                .extracting(ex -> ((DomainException) ex).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    private static DepartmentEntity department(UUID id, UUID parentId) {
        DepartmentEntity entity = new DepartmentEntity();
        entity.setId(id);
        entity.setCode("IT");
        entity.setName("Info");
        entity.setParentId(parentId);
        entity.setActive(true);
        return entity;
    }
}
