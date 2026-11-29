package com.portfolio.domain.scoring.web;

import com.portfolio.common.security.context.SecuritySupport;
import com.portfolio.domain.api.scoring.AssessmentApi;
import com.portfolio.domain.api.scoring.dto.AssessmentResponse;
import com.portfolio.domain.api.scoring.dto.UpsertAssessmentRequest;
import com.portfolio.domain.scoring.service.AssessmentService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class AssessmentController implements AssessmentApi {

    private final AssessmentService assessments;
    private final SecuritySupport security;

    @Override
    public List<AssessmentResponse> list(UUID projectId, UUID modelId) {
        return assessments.list(projectId, modelId);
    }

    @Override
    public AssessmentResponse upsert(UpsertAssessmentRequest request) {
        return assessments.upsert(request, security.requireUserId());
    }

    @Override
    public AssessmentResponse submit(UUID id) {
        return assessments.submit(id);
    }
}
