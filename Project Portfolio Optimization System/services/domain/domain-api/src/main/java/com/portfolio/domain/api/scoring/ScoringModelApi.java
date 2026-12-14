package com.portfolio.domain.api.scoring;

import com.portfolio.domain.api.scoring.dto.CreateScoringModelRequest;
import com.portfolio.domain.api.scoring.dto.ScoringModelResponse;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;


@RequestMapping("/api/v1/scoring-models")
public interface ScoringModelApi {

    @GetMapping
    List<ScoringModelResponse> list();

    @GetMapping("/{id}")
    ScoringModelResponse get(@PathVariable UUID id);

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ScoringModelResponse create(@Valid @RequestBody CreateScoringModelRequest request);

    @PostMapping("/{id}/activate")
    ScoringModelResponse activate(@PathVariable UUID id);
}
