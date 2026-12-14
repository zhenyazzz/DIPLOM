package com.portfolio.domain.api.portfolio;

import com.portfolio.domain.api.portfolio.dto.ApprovalDecisionRequest;
import com.portfolio.domain.api.portfolio.dto.ApprovalResponse;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

@RequestMapping("/api/v1")
public interface ApprovalApi {

    @GetMapping("/approvals")
    List<ApprovalResponse> list(
            @RequestParam(required = false) String decision,
            @RequestParam(required = false) UUID scenarioId);

    @PostMapping("/scenarios/{id}/approvals")
    ApprovalResponse decide(@PathVariable UUID id, @Valid @RequestBody ApprovalDecisionRequest request);
}
