package com.portfolio.domain.api.scoring;

import com.portfolio.domain.api.scoring.dto.CriterionResponse;
import com.portfolio.domain.api.scoring.dto.CriterionWriteRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;


@RequestMapping("/api/v1/criteria")
public interface CriteriaApi {

    @GetMapping
    List<CriterionResponse> list();

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    CriterionResponse create(@Valid @RequestBody CriterionWriteRequest request);

    @PutMapping("/{id}")
    CriterionResponse update(@PathVariable UUID id, @Valid @RequestBody CriterionWriteRequest request);

    @PostMapping("/{id}/deactivate")
    CriterionResponse deactivate(@PathVariable UUID id);
}
