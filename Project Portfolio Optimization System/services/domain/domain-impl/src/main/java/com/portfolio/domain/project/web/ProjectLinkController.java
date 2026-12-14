package com.portfolio.domain.project.web;

import com.portfolio.common.security.context.SecuritySupport;
import com.portfolio.domain.api.project.ProjectLinkApi;
import com.portfolio.domain.api.project.dto.CreateProjectLinkRequest;
import com.portfolio.domain.api.project.dto.ProjectCardResponse;
import com.portfolio.domain.api.project.dto.ProjectLinkResponse;
import com.portfolio.domain.error.DomainException;
import com.portfolio.domain.project.service.ProjectLinkService;
import com.portfolio.domain.project.service.ProjectQueryService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ProjectLinkController implements ProjectLinkApi {

    private final ProjectLinkService links;
    private final ProjectQueryService queries;
    private final SecuritySupport security;

    @Override
    @PreAuthorize("hasAnyRole('INITIATOR','EXPERT_ANALYST','DECISION_MAKER','ADMIN')")
    public List<ProjectLinkResponse> list(UUID projectId) {
        return links.list(projectId);
    }

    @Override
    @PreAuthorize("hasAnyRole('INITIATOR','ADMIN')")
    public ProjectLinkResponse add(UUID projectId, CreateProjectLinkRequest request) {
        ensureOwnerOrAdmin(projectId);
        return links.add(projectId, request);
    }

    @Override
    @PreAuthorize("hasAnyRole('INITIATOR','ADMIN')")
    public void remove(UUID projectId, UUID linkId) {
        ensureOwnerOrAdmin(projectId);
        links.remove(projectId, linkId);
    }

    private void ensureOwnerOrAdmin(UUID projectId) {
        if (security.hasRole("ADMIN")) {
            return;
        }
        ProjectCardResponse card = queries.get(projectId);
        UUID actor = security.requireUserId();
        if (card.ownerId() == null || !card.ownerId().equals(actor)) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN, "FORBIDDEN", "Only the initiative owner or ADMIN may change project links");
        }
    }
}
