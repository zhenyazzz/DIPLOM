package com.portfolio.domain.reference.service;

import com.portfolio.domain.api.reference.dto.BudgetPeriodCreateRequest;
import com.portfolio.domain.api.reference.dto.BudgetPeriodResponse;
import com.portfolio.domain.api.reference.dto.BudgetPeriodUpdateRequest;
import java.util.List;
import java.util.UUID;

public interface BudgetPeriodService {

    List<BudgetPeriodResponse> list(String status);

    BudgetPeriodResponse get(UUID id);

    BudgetPeriodResponse create(BudgetPeriodCreateRequest request);

    BudgetPeriodResponse update(UUID id, BudgetPeriodUpdateRequest request);

    void delete(UUID id);
}
