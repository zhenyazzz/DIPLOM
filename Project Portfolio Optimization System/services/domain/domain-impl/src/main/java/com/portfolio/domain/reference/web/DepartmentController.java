package com.portfolio.domain.reference.web;

import com.portfolio.domain.api.reference.DepartmentApi;
import com.portfolio.domain.api.reference.dto.DepartmentCreateRequest;
import com.portfolio.domain.api.reference.dto.DepartmentResponse;
import com.portfolio.domain.api.reference.dto.DepartmentUpdateRequest;
import com.portfolio.domain.reference.service.DepartmentService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class DepartmentController implements DepartmentApi {

    private final DepartmentService departments;

    @Override
    @PreAuthorize("hasAnyRole('INITIATOR','EXPERT_ANALYST','DECISION_MAKER','ADMIN')")
    public List<DepartmentResponse> list(Boolean active) {
        return departments.list(active);
    }

    @Override
    @PreAuthorize("hasAnyRole('INITIATOR','EXPERT_ANALYST','DECISION_MAKER','ADMIN')")
    public DepartmentResponse get(UUID id) {
        return departments.get(id);
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    public DepartmentResponse create(DepartmentCreateRequest request) {
        return departments.create(request);
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    public DepartmentResponse update(UUID id, DepartmentUpdateRequest request) {
        return departments.update(id, request);
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    public DepartmentResponse deactivate(UUID id) {
        return departments.deactivate(id);
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    public void delete(UUID id) {
        departments.delete(id);
    }
}
