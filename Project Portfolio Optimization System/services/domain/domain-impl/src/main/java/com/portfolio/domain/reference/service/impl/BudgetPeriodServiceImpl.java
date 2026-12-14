package com.portfolio.domain.reference.service.impl;

import com.portfolio.domain.api.reference.dto.BudgetPeriodCreateRequest;
import com.portfolio.domain.api.reference.dto.BudgetPeriodResponse;
import com.portfolio.domain.api.reference.dto.BudgetPeriodUpdateRequest;
import com.portfolio.domain.reference.entity.BudgetPeriodEntity;
import com.portfolio.domain.reference.repository.BudgetPeriodRepository;
import com.portfolio.domain.reference.service.BudgetPeriodService;
import com.portfolio.domain.reference.support.BudgetPeriodResponses;
import com.portfolio.domain.reference.support.BudgetPeriodStatuses;
import com.portfolio.domain.reference.support.ReferenceConflicts;
import com.portfolio.domain.reference.support.ReferenceTexts;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class BudgetPeriodServiceImpl implements BudgetPeriodService {

    private static final int CODE_MAX = 40;
    private static final int NAME_MAX = 120;

    private final BudgetPeriodRepository periods;

    @Override
    @Transactional(readOnly = true)
    public List<BudgetPeriodResponse> list(String status) {
        if (status == null || status.isBlank()) {
            return periods.findAllByOrderByStartsOnAscCodeAsc().stream()
                    .map(BudgetPeriodResponses::from)
                    .toList();
        }
        String normalized = normalizeStatus(status, true);
        return periods.findByStatusOrderByStartsOnAscCodeAsc(normalized).stream()
                .map(BudgetPeriodResponses::from)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public BudgetPeriodResponse get(UUID id) {
        return BudgetPeriodResponses.from(require(id));
    }

    @Override
    public BudgetPeriodResponse create(BudgetPeriodCreateRequest request) {
        String code = ReferenceTexts.required(request.code(), CODE_MAX, "Code");
        String name = ReferenceTexts.required(request.name(), NAME_MAX, "Name");
        ensureCodeAvailable(code, null);
        assertDates(request.startsOn(), request.endsOn());
        BudgetPeriodEntity entity = new BudgetPeriodEntity();
        entity.setCode(code);
        entity.setName(name);
        entity.setStartsOn(request.startsOn());
        entity.setEndsOn(request.endsOn());
        entity.setStatus(normalizeStatus(request.status(), false));
        return save(entity);
    }

    @Override
    public BudgetPeriodResponse update(UUID id, BudgetPeriodUpdateRequest request) {
        BudgetPeriodEntity entity = require(id);
        String code = ReferenceTexts.required(request.code(), CODE_MAX, "Code");
        String name = ReferenceTexts.required(request.name(), NAME_MAX, "Name");
        ensureCodeAvailable(code, id);
        assertDates(request.startsOn(), request.endsOn());
        entity.setCode(code);
        entity.setName(name);
        entity.setStartsOn(request.startsOn());
        entity.setEndsOn(request.endsOn());
        entity.setStatus(normalizeStatus(request.status(), true));
        return save(entity);
    }

    @Override
    public void delete(UUID id) {
        BudgetPeriodEntity entity = require(id);
        if (periods.countScenarioReferences(id) > 0) {
            throw ReferenceConflicts.inUse("Budget period is referenced by a scenario and cannot be deleted");
        }
        try {
            periods.delete(entity);
            periods.flush();
        } catch (DataIntegrityViolationException ex) {
            throw ReferenceConflicts.inUse("Budget period is referenced by a scenario and cannot be deleted");
        }
    }

    private BudgetPeriodResponse save(BudgetPeriodEntity entity) {
        try {
            BudgetPeriodEntity saved = periods.save(entity);
            periods.flush();
            return BudgetPeriodResponses.from(saved);
        } catch (DataIntegrityViolationException ex) {
            if (ReferenceConflicts.uniqueViolation(ex)) {
                throw ReferenceConflicts.duplicateCode("Budget period code already exists");
            }
            throw ex;
        }
    }

    private void ensureCodeAvailable(String code, UUID currentId) {
        boolean taken = currentId == null
                ? periods.existsByCode(code)
                : periods.existsByCodeAndIdNot(code, currentId);
        if (taken) {
            throw ReferenceConflicts.duplicateCode("Budget period code already exists");
        }
    }

    private static void assertDates(LocalDate startsOn, LocalDate endsOn) {
        if (startsOn == null || endsOn == null || endsOn.isBefore(startsOn)) {
            throw ReferenceConflicts.badRequest("INVALID_PERIOD", "Budget period end is before start");
        }
    }

    private static String normalizeStatus(String raw, boolean required) {
        if (raw == null || raw.isBlank()) {
            if (required) {
                throw ReferenceConflicts.badRequest("INVALID_STATUS", "Budget period status is required");
            }
            return BudgetPeriodStatuses.OPEN;
        }
        String status = raw.trim().toUpperCase();
        if (!BudgetPeriodStatuses.allowed(status)) {
            throw ReferenceConflicts.badRequest("INVALID_STATUS", "Budget period status is invalid");
        }
        return status;
    }

    private BudgetPeriodEntity require(UUID id) {
        return periods.findById(id)
                .orElseThrow(() -> ReferenceConflicts.notFound("Budget period not found"));
    }
}
