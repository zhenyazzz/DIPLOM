package com.portfolio.gateway.graphql;

import com.portfolio.common.security.jwt.AccessTokenClaims;
import com.portfolio.gateway.catalog.command.RegisterInitiativeCommand;
import com.portfolio.gateway.catalog.model.ProjectCard;
import com.portfolio.gateway.catalog.service.PortfolioCommandService;
import lombok.RequiredArgsConstructor;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.ContextValue;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.stereotype.Controller;

@Controller
@RequiredArgsConstructor
public class PortfolioMutationController {

    private final PortfolioCommandService commands;

    @MutationMapping
    public ProjectCard registerInitiative(
            @Argument RegisterInitiativeCommand input,
            @ContextValue(name = "accessTokenClaims") AccessTokenClaims accessTokenClaims) {
        return commands.registerInitiative(input, requireClaims(accessTokenClaims));
    }

    @MutationMapping
    public ProjectCard submitInitiative(
            @Argument String id, @ContextValue(name = "accessTokenClaims") AccessTokenClaims accessTokenClaims) {
        return commands.submitInitiative(id, requireClaims(accessTokenClaims));
    }

    @MutationMapping
    public ProjectCard startReview(@Argument String id) {
        return commands.startReview(id);
    }

    @MutationMapping
    public ProjectCard completeEvaluation(@Argument String id) {
        return commands.completeEvaluation(id);
    }

    @MutationMapping
    public ProjectCard approveForPortfolio(@Argument String id) {
        return commands.approveForPortfolio(id);
    }

    @MutationMapping
    public ProjectCard returnForRevision(@Argument String id, @Argument String reason) {
        return commands.returnForRevision(id, reason);
    }

    @MutationMapping
    public ProjectCard rejectInitiative(@Argument String id, @Argument String reason) {
        return commands.rejectInitiative(id, reason);
    }

    @MutationMapping
    public ProjectCard archiveInitiative(@Argument String id) {
        return commands.archiveInitiative(id);
    }

    @MutationMapping
    public ProjectCard unarchiveInitiative(@Argument String id) {
        return commands.unarchiveInitiative(id);
    }

    private static AccessTokenClaims requireClaims(AccessTokenClaims claims) {
        if (claims == null || claims.subject() == null) {
            throw GraphqlSecurityException.unauthorized("Authentication required");
        }
        return claims;
    }
}
