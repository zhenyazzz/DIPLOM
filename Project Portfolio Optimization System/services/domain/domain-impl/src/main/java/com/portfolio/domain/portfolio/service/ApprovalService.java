package com.portfolio.domain.portfolio.service;

import com.portfolio.domain.api.portfolio.dto.ApprovalDecisionRequest;
import com.portfolio.domain.api.portfolio.dto.ApprovalResponse;
import java.util.List;
import java.util.UUID;

public interface ApprovalService {

    List<ApprovalResponse> list(String decision, UUID scenarioId);

    ApprovalResponse decide(UUID scenarioId, ApprovalDecisionRequest request, UUID actorId);
}
