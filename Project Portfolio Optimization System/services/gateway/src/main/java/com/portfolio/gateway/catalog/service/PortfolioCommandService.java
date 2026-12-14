package com.portfolio.gateway.catalog.service;

import com.portfolio.common.security.jwt.AccessTokenClaims;
import com.portfolio.gateway.catalog.command.RegisterInitiativeCommand;
import com.portfolio.gateway.catalog.exception.InvalidProjectIdException;
import com.portfolio.gateway.catalog.exception.ProjectNotFoundException;
import com.portfolio.gateway.catalog.model.GoalContributionCard;
import com.portfolio.gateway.catalog.model.ParticipantCard;
import com.portfolio.gateway.catalog.model.ProjectCard;
import com.portfolio.gateway.catalog.model.ProjectSnapshot;
import com.portfolio.gateway.catalog.port.DomainProjectCatalog;
import com.portfolio.gateway.catalog.port.ParticipantDirectory;
import com.portfolio.gateway.graphql.GraphqlSecurityException;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PortfolioCommandService {

    private final DomainProjectCatalog projects;
    private final ParticipantDirectory participants;

    public ProjectCard registerInitiative(RegisterInitiativeCommand input, AccessTokenClaims claims) {
        requireClaims(claims);
        RegisterInitiativeCommand owned = new RegisterInitiativeCommand(
                input.code(),
                input.title(),
                input.description(),
                input.departmentCode(),
                claims.subject().toString(),
                input.requestedBudget(),
                input.goals(),
                input.businessCase(),
                input.plannedStart(),
                input.plannedFinish(),
                input.riskCategory(),
                input.currency());
        return toCard(projects.register(owned));
    }

    public ProjectCard submitInitiative(String rawId, AccessTokenClaims claims) {
        requireClaims(claims);
        UUID id = parseId(rawId);
        ProjectSnapshot snapshot = projects
                .findById(id)
                .orElseThrow(() -> new ProjectNotFoundException(id));
        assertCanSubmit(snapshot, claims);
        return toCard(projects.submit(id));
    }

    public ProjectCard startReview(String rawId) {
        return toCard(projects.startReview(parseId(rawId)));
    }

    public ProjectCard completeEvaluation(String rawId) {
        return toCard(projects.completeEvaluation(parseId(rawId)));
    }

    public ProjectCard approveForPortfolio(String rawId) {
        return toCard(projects.approve(parseId(rawId)));
    }

    public ProjectCard returnForRevision(String rawId, String reason) {
        return toCard(projects.returnForRevision(parseId(rawId), reason));
    }

    public ProjectCard rejectInitiative(String rawId, String reason) {
        return toCard(projects.reject(parseId(rawId), reason));
    }

    public ProjectCard archiveInitiative(String rawId) {
        return toCard(projects.archive(parseId(rawId)));
    }

    public ProjectCard unarchiveInitiative(String rawId) {
        return toCard(projects.unarchive(parseId(rawId)));
    }

    private static void assertCanSubmit(ProjectSnapshot snapshot, AccessTokenClaims claims) {
        if ("ADMIN".equals(claims.role())) {
            return;
        }
        if (snapshot.ownerId() != null && snapshot.ownerId().equals(claims.subject())) {
            return;
        }
        throw GraphqlSecurityException.forbidden("Only the initiative owner or ADMIN may submit");
    }

    private static void requireClaims(AccessTokenClaims claims) {
        if (claims == null || claims.subject() == null) {
            throw GraphqlSecurityException.unauthorized("Authentication required");
        }
    }

    private ProjectCard toCard(ProjectSnapshot snapshot) {
        ParticipantCard initiator = participants.findById(snapshot.ownerId()).orElse(null);
        List<GoalContributionCard> goals = snapshot.goals().stream()
                .sorted(Comparator.comparing(item -> item.goal().code()))
                .toList();
        return new ProjectCard(
                snapshot.id(),
                snapshot.code(),
                snapshot.title(),
                snapshot.description(),
                snapshot.status(),
                snapshot.requestedBudget(),
                snapshot.department(),
                goals,
                initiator,
                snapshot.statusReason(),
                snapshot.businessCase(),
                snapshot.plannedStart(),
                snapshot.plannedFinish(),
                snapshot.riskCategory(),
                snapshot.currency());
    }

    private static UUID parseId(String rawId) {
        try {
            return UUID.fromString(rawId);
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw new InvalidProjectIdException();
        }
    }
}
