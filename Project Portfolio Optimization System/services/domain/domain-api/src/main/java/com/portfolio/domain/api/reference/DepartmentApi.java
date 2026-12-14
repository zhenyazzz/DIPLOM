package com.portfolio.domain.api.reference;

import com.portfolio.domain.api.reference.dto.DepartmentCreateRequest;
import com.portfolio.domain.api.reference.dto.DepartmentResponse;
import com.portfolio.domain.api.reference.dto.DepartmentUpdateRequest;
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

@RequestMapping("/api/v1/reference/departments")
public interface DepartmentApi {

    @GetMapping
    List<DepartmentResponse> list(@RequestParam(required = false) Boolean active);

    @GetMapping("/{id}")
    DepartmentResponse get(@PathVariable UUID id);

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    DepartmentResponse create(@Valid @RequestBody DepartmentCreateRequest request);

    @PutMapping("/{id}")
    DepartmentResponse update(@PathVariable UUID id, @Valid @RequestBody DepartmentUpdateRequest request);

    @PostMapping("/{id}/deactivate")
    DepartmentResponse deactivate(@PathVariable UUID id);

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable UUID id);
}
