package com.portfolio.domain.api.reference;

import com.portfolio.domain.api.reference.dto.StrategicGoalCreateRequest;
import com.portfolio.domain.api.reference.dto.StrategicGoalResponse;
import com.portfolio.domain.api.reference.dto.StrategicGoalUpdateRequest;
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

@RequestMapping("/api/v1/reference/strategic-goals")
public interface StrategicGoalApi {

    @GetMapping
    List<StrategicGoalResponse> list(@RequestParam(required = false) Boolean active);

    @GetMapping("/{id}")
    StrategicGoalResponse get(@PathVariable UUID id);

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    StrategicGoalResponse create(@Valid @RequestBody StrategicGoalCreateRequest request);

    @PutMapping("/{id}")
    StrategicGoalResponse update(@PathVariable UUID id, @Valid @RequestBody StrategicGoalUpdateRequest request);

    @PostMapping("/{id}/deactivate")
    StrategicGoalResponse deactivate(@PathVariable UUID id);

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable UUID id);
}
