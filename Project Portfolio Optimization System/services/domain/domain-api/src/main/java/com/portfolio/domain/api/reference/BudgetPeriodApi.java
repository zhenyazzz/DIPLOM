package com.portfolio.domain.api.reference;

import com.portfolio.domain.api.reference.dto.BudgetPeriodCreateRequest;
import com.portfolio.domain.api.reference.dto.BudgetPeriodResponse;
import com.portfolio.domain.api.reference.dto.BudgetPeriodUpdateRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;

@RequestMapping("/api/v1/reference/budget-periods")
public interface BudgetPeriodApi {

    @GetMapping
    List<BudgetPeriodResponse> list(@RequestParam(required = false) String status);

    @GetMapping("/{id}")
    BudgetPeriodResponse get(@PathVariable UUID id);

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    BudgetPeriodResponse create(@Valid @RequestBody BudgetPeriodCreateRequest request);

    @PutMapping("/{id}")
    BudgetPeriodResponse update(@PathVariable UUID id, @Valid @RequestBody BudgetPeriodUpdateRequest request);

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable UUID id);
}
