package com.portfolio.domain.api.portfolio;

import com.portfolio.domain.api.portfolio.dto.AddScenarioItemRequest;
import com.portfolio.domain.api.portfolio.dto.CreateScenarioRequest;
import com.portfolio.domain.api.portfolio.dto.ReadinessResponse;
import com.portfolio.domain.api.portfolio.dto.ScenarioListResponse;
import com.portfolio.domain.api.portfolio.dto.ScenarioResponse;
import com.portfolio.domain.api.portfolio.dto.UpdateScenarioConstraintsRequest;
import com.portfolio.domain.api.portfolio.dto.UpdateScenarioItemRequest;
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

@RequestMapping("/api/v1/scenarios")
public interface ScenarioApi {

    @GetMapping
    ScenarioListResponse list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size);

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ScenarioResponse create(@Valid @RequestBody CreateScenarioRequest request);

    @GetMapping("/{id}")
    ScenarioResponse get(@PathVariable UUID id);

    @PutMapping("/{id}/constraints")
    ScenarioResponse updateConstraints(
            @PathVariable UUID id, @Valid @RequestBody UpdateScenarioConstraintsRequest request);

    @PostMapping("/{id}/items")
    ScenarioResponse addItem(@PathVariable UUID id, @Valid @RequestBody AddScenarioItemRequest request);

    @PutMapping("/{id}/items/{projectId}")
    ScenarioResponse updateItem(
            @PathVariable UUID id,
            @PathVariable UUID projectId,
            @Valid @RequestBody UpdateScenarioItemRequest request);

    @DeleteMapping("/{id}/items/{projectId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeItem(@PathVariable UUID id, @PathVariable UUID projectId);

    @GetMapping("/{id}/readiness")
    ReadinessResponse readiness(@PathVariable UUID id);
}
