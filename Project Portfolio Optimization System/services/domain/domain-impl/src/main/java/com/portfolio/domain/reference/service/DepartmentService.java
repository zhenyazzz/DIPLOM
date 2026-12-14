package com.portfolio.domain.reference.service;

import com.portfolio.domain.api.reference.dto.DepartmentCreateRequest;
import com.portfolio.domain.api.reference.dto.DepartmentResponse;
import com.portfolio.domain.api.reference.dto.DepartmentUpdateRequest;
import java.util.List;
import java.util.UUID;

public interface DepartmentService {

    List<DepartmentResponse> list(Boolean active);

    DepartmentResponse get(UUID id);

    DepartmentResponse create(DepartmentCreateRequest request);

    DepartmentResponse update(UUID id, DepartmentUpdateRequest request);

    DepartmentResponse deactivate(UUID id);

    void delete(UUID id);
}
