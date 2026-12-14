package com.portfolio.domain.reference.web;

import com.portfolio.domain.api.reference.BudgetPeriodApi;
import com.portfolio.domain.api.reference.dto.BudgetPeriodCreateRequest;
import com.portfolio.domain.api.reference.dto.BudgetPeriodResponse;
import com.portfolio.domain.api.reference.dto.BudgetPeriodUpdateRequest;
import com.portfolio.domain.reference.service.BudgetPeriodService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class BudgetPeriodController implements BudgetPeriodApi {

    private final BudgetPeriodService periods;

    @Override
    @PreAuthorize("hasAnyRole('INITIATOR','EXPERT_ANALYST','DECISION_MAKER','ADMIN')")
    public List<BudgetPeriodResponse> list(String status) {
        return periods.list(status);
    }

    @Override
    @PreAuthorize("hasAnyRole('INITIATOR','EXPERT_ANALYST','DECISION_MAKER','ADMIN')")
    public BudgetPeriodResponse get(UUID id) {
        return periods.get(id);
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    public BudgetPeriodResponse create(BudgetPeriodCreateRequest request) {
        return periods.create(request);
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    public BudgetPeriodResponse update(UUID id, BudgetPeriodUpdateRequest request) {
        return periods.update(id, request);
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    public void delete(UUID id) {
        periods.delete(id);
    }
}
