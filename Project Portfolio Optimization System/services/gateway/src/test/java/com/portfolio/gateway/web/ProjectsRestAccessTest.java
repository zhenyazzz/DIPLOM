package com.portfolio.gateway.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class ProjectsRestAccessTest {

    @Test
    void matchesProjectsApiAcceptsCollectionAndItemPaths() {
        assertThat(ProjectsRestAccess.matchesProjectsApi("/api/v1/projects")).isTrue();
        assertThat(ProjectsRestAccess.matchesProjectsApi("/api/v1/projects/")).isTrue();
        assertThat(ProjectsRestAccess.matchesProjectsApi("/api/v1/projects/abc")).isTrue();
        assertThat(ProjectsRestAccess.matchesProjectsApi("/api/v1/other")).isFalse();
        assertThat(ProjectsRestAccess.matchesProjectsApi(null)).isFalse();
        assertThat(ProjectsRestAccess.matchesProjectsApi("   ")).isFalse();
    }

    @Test
    void operationMapsGetAndLifecyclePosts() {
        assertThat(ProjectsRestAccess.operation("GET", "/api/v1/projects")).contains("projects");
        assertThat(ProjectsRestAccess.operation("HEAD", "/api/v1/projects/x")).contains("project");
        assertThat(ProjectsRestAccess.operation("POST", "/api/v1/projects")).contains("registerInitiative");
        assertThat(ProjectsRestAccess.operation("POST", "/api/v1/projects/x/submit")).contains("submitInitiative");
        assertThat(ProjectsRestAccess.operation("POST", "/api/v1/projects/x/start-review")).contains("startReview");
        assertThat(ProjectsRestAccess.operation("POST", "/api/v1/projects/x/complete-evaluation"))
                .contains("completeEvaluation");
        assertThat(ProjectsRestAccess.operation("POST", "/api/v1/projects/x/approve"))
                .contains("approveForPortfolio");
        assertThat(ProjectsRestAccess.operation("POST", "/api/v1/projects/x/return"))
                .contains("returnForRevision");
        assertThat(ProjectsRestAccess.operation("POST", "/api/v1/projects/x/reject"))
                .contains("rejectInitiative");
        assertThat(ProjectsRestAccess.operation("POST", "/api/v1/projects/x/archive"))
                .contains("archiveInitiative");
        assertThat(ProjectsRestAccess.operation("POST", "/api/v1/projects/x/unarchive"))
                .contains("unarchiveInitiative");
    }

    @Test
    void operationRejectsUnknownShapes() {
        assertThat(ProjectsRestAccess.operation("GET", "/api/v1/projects/x/extra")).isEmpty();
        assertThat(ProjectsRestAccess.operation("PUT", "/api/v1/projects")).isEmpty();
        assertThat(ProjectsRestAccess.operation("POST", "/api/v1/projects/x/unknown")).isEmpty();
        assertThat(ProjectsRestAccess.operation(null, "/api/v1/projects")).isEmpty();
        assertThat(ProjectsRestAccess.operation("GET", "/api/v1/other")).isEmpty();
    }

    @Test
    void isAllowedEnforcesRoleMatrixAndBlankRole() {
        assertThat(ProjectsRestAccess.isAllowed("GET", "/api/v1/projects", "INITIATOR")).isTrue();
        assertThat(ProjectsRestAccess.isAllowed("POST", "/api/v1/projects", "EXPERT_ANALYST")).isFalse();
        assertThat(ProjectsRestAccess.isAllowed("POST", "/api/v1/projects/x/unarchive", "ADMIN")).isTrue();
        assertThat(ProjectsRestAccess.isAllowed("POST", "/api/v1/projects/x/unarchive", "INITIATOR")).isFalse();
        assertThat(ProjectsRestAccess.isAllowed("POST", "/api/v1/projects/x/unknown", "ADMIN")).isFalse();
        assertThat(ProjectsRestAccess.isAllowed("GET", "/api/v1/projects", null)).isFalse();
        assertThat(ProjectsRestAccess.isAllowed("GET", "/api/v1/projects", "  ")).isFalse();
        assertThat(ProjectsRestAccess.isAllowed("GET", "/api/v1/projects", "NO_SUCH_ROLE")).isFalse();
    }

    @Test
    void operationMapsUpdateDeleteAndLinks() {
        assertThat(ProjectsRestAccess.operation("PUT", "/api/v1/projects/x")).contains("updateProject");
        assertThat(ProjectsRestAccess.operation("DELETE", "/api/v1/projects/x")).contains("deleteProject");
        assertThat(ProjectsRestAccess.operation("GET", "/api/v1/projects/x/links")).contains("projectLinks");
        assertThat(ProjectsRestAccess.operation("POST", "/api/v1/projects/x/links")).contains("addProjectLink");
        assertThat(ProjectsRestAccess.operation("DELETE", "/api/v1/projects/x/links/y")).contains("removeProjectLink");
        assertThat(ProjectsRestAccess.isAllowed("PUT", "/api/v1/projects/x", "INITIATOR")).isTrue();
        assertThat(ProjectsRestAccess.isAllowed("PUT", "/api/v1/projects/x", "EXPERT_ANALYST")).isFalse();
        assertThat(ProjectsRestAccess.isAllowed("DELETE", "/api/v1/projects/x", "ADMIN")).isTrue();
        assertThat(ProjectsRestAccess.isAllowed("DELETE", "/api/v1/projects/x", "INITIATOR")).isFalse();
        assertThat(ProjectsRestAccess.isAllowed("GET", "/api/v1/projects/x/links", "DECISION_MAKER")).isTrue();
    }

    @Test
    void operationReturnsEmptyOptionalType() {
        Optional<String> missing = ProjectsRestAccess.operation("DELETE", "/api/v1/projects");
        assertThat(missing).isInstanceOf(Optional.class).isEmpty();
    }
}
