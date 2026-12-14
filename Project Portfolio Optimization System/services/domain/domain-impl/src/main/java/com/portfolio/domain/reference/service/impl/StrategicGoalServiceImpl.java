package com.portfolio.domain.reference.service.impl;

import com.portfolio.domain.api.reference.dto.StrategicGoalCreateRequest;
import com.portfolio.domain.api.reference.dto.StrategicGoalResponse;
import com.portfolio.domain.api.reference.dto.StrategicGoalUpdateRequest;
import com.portfolio.domain.reference.entity.StrategicGoalEntity;
import com.portfolio.domain.reference.repository.StrategicGoalRepository;
import com.portfolio.domain.reference.service.StrategicGoalService;
import com.portfolio.domain.reference.support.ReferenceConflicts;
import com.portfolio.domain.reference.support.ReferenceTexts;
import com.portfolio.domain.reference.support.StrategicGoalResponses;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class StrategicGoalServiceImpl implements StrategicGoalService {

    private static final int CODE_MAX = 50;
    private static final int NAME_MAX = 200;
    private static final int DESCRIPTION_MAX = 4000;

    private final StrategicGoalRepository goals;

    @Override
    @Transactional(readOnly = true)
    public List<StrategicGoalResponse> list(Boolean active) {
        List<StrategicGoalEntity> found = active == null
                ? goals.findAllByOrderByCodeAsc()
                : goals.findByActiveOrderByCodeAsc(active);
        return found.stream().map(StrategicGoalResponses::from).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public StrategicGoalResponse get(UUID id) {
        return StrategicGoalResponses.from(require(id));
    }

    @Override
    @CacheEvict(cacheNames = "strategic-goals", allEntries = true)
    public StrategicGoalResponse create(StrategicGoalCreateRequest request) {
        String code = ReferenceTexts.required(request.code(), CODE_MAX, "Code");
        String name = ReferenceTexts.required(request.name(), NAME_MAX, "Name");
        ensureCodeAvailable(code, null);
        StrategicGoalEntity entity = new StrategicGoalEntity();
        entity.setCode(code);
        entity.setName(name);
        entity.setDescription(ReferenceTexts.optional(request.description(), DESCRIPTION_MAX, "Description"));
        entity.setPriority(priority(request.priority(), true));
        entity.setActive(request.active() == null || request.active());
        return save(entity);
    }

    @Override
    @CacheEvict(cacheNames = "strategic-goals", allEntries = true)
    public StrategicGoalResponse update(UUID id, StrategicGoalUpdateRequest request) {
        StrategicGoalEntity entity = require(id);
        String code = ReferenceTexts.required(request.code(), CODE_MAX, "Code");
        String name = ReferenceTexts.required(request.name(), NAME_MAX, "Name");
        ensureCodeAvailable(code, id);
        if (request.active() == null) {
            throw ReferenceConflicts.badRequest("INVALID_REFERENCE", "Active flag is required");
        }
        entity.setCode(code);
        entity.setName(name);
        entity.setDescription(ReferenceTexts.optional(request.description(), DESCRIPTION_MAX, "Description"));
        entity.setPriority(priority(request.priority(), false));
        entity.setActive(request.active());
        return save(entity);
    }

    @Override
    @CacheEvict(cacheNames = "strategic-goals", allEntries = true)
    public StrategicGoalResponse deactivate(UUID id) {
        StrategicGoalEntity entity = require(id);
        entity.setActive(false);
        return save(entity);
    }

    @Override
    @CacheEvict(cacheNames = "strategic-goals", allEntries = true)
    public void delete(UUID id) {
        StrategicGoalEntity entity = require(id);
        if (goals.countProjectReferences(id) > 0) {
            throw ReferenceConflicts.inUse("Strategic goal is referenced and cannot be deleted");
        }
        try {
            goals.delete(entity);
            goals.flush();
        } catch (DataIntegrityViolationException ex) {
            throw ReferenceConflicts.inUse("Strategic goal is referenced and cannot be deleted");
        }
    }

    private StrategicGoalResponse save(StrategicGoalEntity entity) {
        try {
            StrategicGoalEntity saved = goals.save(entity);
            goals.flush();
            return StrategicGoalResponses.from(saved);
        } catch (DataIntegrityViolationException ex) {
            if (ReferenceConflicts.uniqueViolation(ex)) {
                throw ReferenceConflicts.duplicateCode("Strategic goal code already exists");
            }
            throw ex;
        }
    }

    private void ensureCodeAvailable(String code, UUID currentId) {
        boolean taken = currentId == null
                ? goals.existsByCode(code)
                : goals.existsByCodeAndIdNot(code, currentId);
        if (taken) {
            throw ReferenceConflicts.duplicateCode("Strategic goal code already exists");
        }
    }

    private static int priority(Integer priority, boolean defaultWhenMissing) {
        if (priority == null && defaultWhenMissing) {
            return 1;
        }
        if (priority == null || priority < 1) {
            throw ReferenceConflicts.badRequest("INVALID_REFERENCE", "Priority must be positive");
        }
        return priority;
    }

    private StrategicGoalEntity require(UUID id) {
        return goals.findById(id)
                .orElseThrow(() -> ReferenceConflicts.notFound("Strategic goal not found"));
    }
}
