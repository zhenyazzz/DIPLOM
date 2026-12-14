package com.portfolio.domain.portfolio.web;

import com.portfolio.common.security.context.SecuritySupport;
import com.portfolio.domain.api.portfolio.ApprovalApi;
import com.portfolio.domain.api.portfolio.dto.ApprovalDecisionRequest;
import com.portfolio.domain.api.portfolio.dto.ApprovalResponse;
import com.portfolio.domain.portfolio.service.ApprovalService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ApprovalController implements ApprovalApi {

    private final ApprovalService approvals;
    private final SecuritySupport security;

    @Override
    @PreAuthorize("hasAnyRole('DECISION_MAKER','ADMIN')")
    public List<ApprovalResponse> list(String decision, UUID scenarioId) {
        return approvals.list(decision, scenarioId);
    }

    @Override
    @PreAuthorize("hasAnyRole('DECISION_MAKER','ADMIN')")
    public ApprovalResponse decide(UUID id, ApprovalDecisionRequest request) {
        return approvals.decide(id, request, security.requireUserId());
    }
}
