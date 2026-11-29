package com.portfolio.domain.api.scoring;

import com.portfolio.domain.api.scoring.dto.AssessmentResponse;
import com.portfolio.domain.api.scoring.dto.UpsertAssessmentRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Expert assessments ({@code /api/v1/assessments}). Writes are draft upsert and submit, not admin CRUD.
 */
@RequestMapping("/api/v1/assessments")
public interface AssessmentApi {

    @GetMapping
    List<AssessmentResponse> list(
            @RequestParam(name = "projectId") UUID projectId,
            @RequestParam(name = "modelId") UUID modelId);

    @PostMapping
    AssessmentResponse upsert(@Valid @RequestBody UpsertAssessmentRequest request);

    @PostMapping("/{id}/submit")
    AssessmentResponse submit(@PathVariable UUID id);
}
