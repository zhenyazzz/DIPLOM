package com.portfolio.domain.scoring.service;

import com.portfolio.domain.api.scoring.dto.AssessmentResponse;
import com.portfolio.domain.api.scoring.dto.UpsertAssessmentRequest;
import java.util.List;
import java.util.UUID;

public interface AssessmentService {

    List<AssessmentResponse> list(UUID projectId, UUID modelId);

    AssessmentResponse upsert(UpsertAssessmentRequest request, UUID expertId);

    AssessmentResponse submit(UUID id);
}
