package com.portfolio.gateway.web;

import java.util.Optional;
import java.util.Set;

public final class ProjectsRestAccess {

    private static final Set<String> ANY_AUTHENTICATED =
            Set.of("INITIATOR", "EXPERT_ANALYST", "DECISION_MAKER", "ADMIN");
    private static final Set<String> INITIATOR_OR_ADMIN = Set.of("INITIATOR", "ADMIN");
    private static final Set<String> EXPERT_OR_ADMIN = Set.of("EXPERT_ANALYST", "ADMIN");
    private static final Set<String> DECISION_OR_ADMIN = Set.of("DECISION_MAKER", "ADMIN");
    private static final Set<String> ADMIN_ONLY = Set.of("ADMIN");

    private ProjectsRestAccess() {}

    public static boolean matchesProjectsApi(String path) {
        String normalized = normalize(path);
        return "/api/v1/projects".equals(normalized) || normalized.startsWith("/api/v1/projects/");
    }

    public static Optional<String> operation(String method, String path) {
        String normalized = normalize(path);
        if (!matchesProjectsApi(normalized)) {
            return Optional.empty();
        }
        String upperMethod = method == null ? "" : method.trim().toUpperCase();
        if ("GET".equals(upperMethod) || "HEAD".equals(upperMethod)) {
            if ("/api/v1/projects".equals(normalized)) {
                return Optional.of("projects");
            }
            String rest = normalized.substring("/api/v1/projects/".length());
            if (!rest.isEmpty() && !rest.contains("/")) {
                return Optional.of("project");
            }
            return Optional.empty();
        }
        if (!"POST".equals(upperMethod)) {
            return Optional.empty();
        }
        if ("/api/v1/projects".equals(normalized)) {
            return Optional.of("registerInitiative");
        }
        if (normalized.endsWith("/submit")) {
            return Optional.of("submitInitiative");
        }
        if (normalized.endsWith("/start-review")) {
            return Optional.of("startReview");
        }
        if (normalized.endsWith("/complete-evaluation")) {
            return Optional.of("completeEvaluation");
        }
        if (normalized.endsWith("/approve")) {
            return Optional.of("approveForPortfolio");
        }
        if (normalized.endsWith("/return")) {
            return Optional.of("returnForRevision");
        }
        if (normalized.endsWith("/reject")) {
            return Optional.of("rejectInitiative");
        }
        if (normalized.endsWith("/archive")) {
            return Optional.of("archiveInitiative");
        }
        if (normalized.endsWith("/unarchive")) {
            return Optional.of("unarchiveInitiative");
        }
        return Optional.empty();
    }

    public static boolean isAllowed(String method, String path, String role) {
        if (role == null || role.isBlank()) {
            return false;
        }
        Optional<String> operation = operation(method, path);
        if (operation.isEmpty()) {
            return false;
        }
        return switch (operation.get()) {
            case "project", "projects" -> ANY_AUTHENTICATED.contains(role);
            case "registerInitiative", "submitInitiative" -> INITIATOR_OR_ADMIN.contains(role);
            case "startReview", "completeEvaluation" -> EXPERT_OR_ADMIN.contains(role);
            case "approveForPortfolio", "returnForRevision", "rejectInitiative" ->
                    DECISION_OR_ADMIN.contains(role);
            case "archiveInitiative", "unarchiveInitiative" -> ADMIN_ONLY.contains(role);
            default -> false;
        };
    }

    private static String normalize(String path) {
        if (path == null || path.isBlank()) {
            return "";
        }
        if (path.length() > 1 && path.endsWith("/")) {
            return path.substring(0, path.length() - 1);
        }
        return path;
    }
}
