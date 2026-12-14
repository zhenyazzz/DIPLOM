package com.portfolio.domain.reference.service.impl;

import com.portfolio.domain.api.reference.dto.DepartmentCreateRequest;
import com.portfolio.domain.api.reference.dto.DepartmentResponse;
import com.portfolio.domain.api.reference.dto.DepartmentUpdateRequest;
import com.portfolio.domain.reference.entity.DepartmentEntity;
import com.portfolio.domain.reference.repository.DepartmentRepository;
import com.portfolio.domain.reference.service.DepartmentService;
import com.portfolio.domain.reference.support.DepartmentResponses;
import com.portfolio.domain.reference.support.ReferenceConflicts;
import com.portfolio.domain.reference.support.ReferenceTexts;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class DepartmentServiceImpl implements DepartmentService {

    private static final int CODE_MAX = 40;
    private static final int NAME_MAX = 200;

    private final DepartmentRepository departments;

    @Override
    @Transactional(readOnly = true)
    public List<DepartmentResponse> list(Boolean active) {
        List<DepartmentEntity> found = active == null
                ? departments.findAllByOrderByCodeAsc()
                : departments.findByActiveOrderByCodeAsc(active);
        return found.stream().map(DepartmentResponses::from).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public DepartmentResponse get(UUID id) {
        return DepartmentResponses.from(require(id));
    }

    @Override
    @CacheEvict(cacheNames = "departments", allEntries = true)
    public DepartmentResponse create(DepartmentCreateRequest request) {
        String code = ReferenceTexts.required(request.code(), CODE_MAX, "Code");
        String name = ReferenceTexts.required(request.name(), NAME_MAX, "Name");
        ensureCodeAvailable(code, null);
        assertParent(null, request.parentId());
        DepartmentEntity entity = new DepartmentEntity();
        entity.setCode(code);
        entity.setName(name);
        entity.setParentId(request.parentId());
        entity.setActive(request.active() == null || request.active());
        return save(entity);
    }

    @Override
    @CacheEvict(cacheNames = "departments", allEntries = true)
    public DepartmentResponse update(UUID id, DepartmentUpdateRequest request) {
        DepartmentEntity entity = require(id);
        String code = ReferenceTexts.required(request.code(), CODE_MAX, "Code");
        String name = ReferenceTexts.required(request.name(), NAME_MAX, "Name");
        ensureCodeAvailable(code, id);
        assertParent(id, request.parentId());
        if (request.active() == null) {
            throw ReferenceConflicts.badRequest("INVALID_REFERENCE", "Active flag is required");
        }
        entity.setCode(code);
        entity.setName(name);
        entity.setParentId(request.parentId());
        entity.setActive(request.active());
        return save(entity);
    }

    @Override
    @CacheEvict(cacheNames = "departments", allEntries = true)
    public DepartmentResponse deactivate(UUID id) {
        DepartmentEntity entity = require(id);
        entity.setActive(false);
        return save(entity);
    }

    @Override
    @CacheEvict(cacheNames = "departments", allEntries = true)
    public void delete(UUID id) {
        DepartmentEntity entity = require(id);
        if (departments.countProjectReferences(id) > 0 || departments.existsByParentId(id)) {
            throw ReferenceConflicts.inUse("Department is referenced and cannot be deleted");
        }
        try {
            departments.delete(entity);
            departments.flush();
        } catch (DataIntegrityViolationException ex) {
            throw ReferenceConflicts.inUse("Department is referenced and cannot be deleted");
        }
    }

    private DepartmentResponse save(DepartmentEntity entity) {
        try {
            DepartmentEntity saved = departments.save(entity);
            departments.flush();
            return DepartmentResponses.from(saved);
        } catch (DataIntegrityViolationException ex) {
            if (ReferenceConflicts.uniqueViolation(ex)) {
                throw ReferenceConflicts.duplicateCode("Department code already exists");
            }
            throw ex;
        }
    }

    private void ensureCodeAvailable(String code, UUID currentId) {
        boolean taken = currentId == null
                ? departments.existsByCode(code)
                : departments.existsByCodeAndIdNot(code, currentId);
        if (taken) {
            throw ReferenceConflicts.duplicateCode("Department code already exists");
        }
    }

    private void assertParent(UUID selfId, UUID parentId) {
        if (parentId == null) {
            return;
        }
        if (selfId != null && selfId.equals(parentId)) {
            throw ReferenceConflicts.badRequest("PARENT_CYCLE", "Department cannot be its own parent");
        }
        Set<UUID> seen = new HashSet<>();
        UUID cursor = parentId;
        while (cursor != null) {
            if (!seen.add(cursor) || (selfId != null && cursor.equals(selfId))) {
                throw ReferenceConflicts.badRequest(
                        "PARENT_CYCLE", "Department parent hierarchy contains a cycle");
            }
            UUID current = cursor;
            DepartmentEntity parent = departments
                    .findById(current)
                    .orElseThrow(() -> ReferenceConflicts.badRequest(
                            "UNKNOWN_DEPARTMENT", "Parent department not found"));
            cursor = parent.getParentId();
        }
    }

    private DepartmentEntity require(UUID id) {
        return departments
                .findById(id)
                .orElseThrow(() -> ReferenceConflicts.notFound("Department not found"));
    }
}
