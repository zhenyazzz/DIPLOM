package com.portfolio.domain.project.web;

import com.portfolio.common.security.context.SecuritySupport;
import com.portfolio.domain.api.project.ProjectCommandApi;
import com.portfolio.domain.api.project.dto.ProjectCardResponse;
import com.portfolio.domain.api.project.dto.RegisterProjectRequest;
import com.portfolio.domain.api.project.dto.StatusReasonRequest;
import com.portfolio.domain.api.project.dto.UpdateProjectRequest;
import com.portfolio.domain.error.DomainException;
import com.portfolio.domain.project.service.ProjectLifecycleService;
import com.portfolio.domain.project.service.ProjectQueryService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ProjectCommandController implements ProjectCommandApi {

    private final ProjectLifecycleService lifecycle;
    private final ProjectQueryService queries;
    private final SecuritySupport security;

    @Override
    @PreAuthorize("hasAnyRole('INITIATOR','ADMIN')")
    public ProjectCardResponse register(RegisterProjectRequest request) {
        UUID ownerId = security.requireUserId();
        RegisterProjectRequest owned = new RegisterProjectRequest(
                request.code(),
                request.title(),
                request.description(),
                request.departmentId(),
                ownerId,
                request.requestedBudget(),
                request.goals(),
                request.businessCase(),
                request.plannedStart(),
                request.plannedFinish(),
                request.riskCategory(),
                request.currency());
        return lifecycle.register(owned);
    }

    @Override
    @PreAuthorize("hasAnyRole('INITIATOR','ADMIN')")
    public ProjectCardResponse update(UUID id, UpdateProjectRequest request) {
        ensureOwnerOrAdmin(id, "Only the initiative owner or ADMIN may update the project card");
        return lifecycle.update(id, request);
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    public ProjectCardResponse delete(UUID id) {
        return lifecycle.archive(id);
    }

    @Override
    @PreAuthorize("hasAnyRole('INITIATOR','ADMIN')")
    public ProjectCardResponse submit(UUID id) {
        ensureOwnerOrAdmin(id, "Only the initiative owner or ADMIN may submit");
        return lifecycle.submit(id);
    }

    @Override
    @PreAuthorize("hasAnyRole('EXPERT_ANALYST','ADMIN')")
    public ProjectCardResponse startReview(UUID id) {
        return lifecycle.startReview(id);
    }

    @Override
    @PreAuthorize("hasAnyRole('EXPERT_ANALYST','ADMIN')")
    public ProjectCardResponse completeEvaluation(UUID id) {
        return lifecycle.completeEvaluation(id);
    }

    @Override
    @PreAuthorize("hasAnyRole('DECISION_MAKER','ADMIN')")
    public ProjectCardResponse approve(UUID id) {
        return lifecycle.approveForPortfolio(id);
    }

    @Override
    @PreAuthorize("hasAnyRole('DECISION_MAKER','ADMIN')")
    public ProjectCardResponse returnForRevision(UUID id, String reason, StatusReasonRequest body) {
        return lifecycle.returnForRevision(id, reasonOf(reason, body));
    }

    @Override
    @PreAuthorize("hasAnyRole('DECISION_MAKER','ADMIN')")
    public ProjectCardResponse reject(UUID id, String reason, StatusReasonRequest body) {
        return lifecycle.reject(id, reasonOf(reason, body));
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    public ProjectCardResponse archive(UUID id) {
        return lifecycle.archive(id);
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    public ProjectCardResponse unarchive(UUID id) {
        return lifecycle.unarchive(id);
    }

    private void ensureOwnerOrAdmin(UUID id, String message) {
        if (security.hasRole("ADMIN")) {
            return;
        }
        ProjectCardResponse card = queries.get(id);
        UUID actor = security.requireUserId();
        if (card.ownerId() == null || !card.ownerId().equals(actor)) {
            throw new DomainException(HttpStatus.FORBIDDEN, "FORBIDDEN", message);
        }
    }

    private static String reasonOf(String reason, StatusReasonRequest body) {
        if (body != null && body.reason() != null && !body.reason().isBlank()) {
            return body.reason();
        }
        return reason;
    }
}
