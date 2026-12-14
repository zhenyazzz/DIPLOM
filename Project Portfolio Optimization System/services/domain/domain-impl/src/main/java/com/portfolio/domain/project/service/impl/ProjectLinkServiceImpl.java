package com.portfolio.domain.project.service.impl;

import com.portfolio.domain.api.project.dto.CreateProjectLinkRequest;
import com.portfolio.domain.api.project.dto.ProjectLinkResponse;
import com.portfolio.domain.error.DomainException;
import com.portfolio.domain.project.entity.ProjectLinkEntity;
import com.portfolio.domain.project.repository.ProjectLinkRepository;
import com.portfolio.domain.project.repository.ProjectRepository;
import com.portfolio.domain.project.service.ProjectLinkService;
import com.portfolio.domain.project.support.ProjectLinkTypes;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class ProjectLinkServiceImpl implements ProjectLinkService {

    private final ProjectRepository projects;
    private final ProjectLinkRepository links;

    @Override
    @Transactional(readOnly = true)
    public List<ProjectLinkResponse> list(UUID projectId) {
        requireProject(projectId);
        return links.findByFromProjectIdOrToProjectId(projectId, projectId).stream()
                .sorted(Comparator
                        .comparing(ProjectLinkEntity::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(ProjectLinkEntity::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(ProjectLinkServiceImpl::toResponse)
                .toList();
    }

    @Override
    public ProjectLinkResponse add(UUID projectId, CreateProjectLinkRequest request) {
        if (request == null || request.toProjectId() == null) {
            throw badRequest("UNKNOWN_PROJECT", "Linked project is required");
        }
        String linkType = normalizeType(request.linkType());
        if (projectId.equals(request.toProjectId())) {
            throw badRequest("SELF_LINK", "A project cannot link to itself");
        }
        requireProject(projectId);
        requireProject(request.toProjectId());
        UUID fromId = projectId;
        UUID toId = request.toProjectId();
        if (ProjectLinkTypes.MUTUAL_EXCLUSION.equals(linkType) && fromId.compareTo(toId) > 0) {
            UUID swap = fromId;
            fromId = toId;
            toId = swap;
        }
        if (links.existsByFromProjectIdAndToProjectIdAndLinkType(fromId, toId, linkType)) {
            throw conflict();
        }
        if (ProjectLinkTypes.DEPENDENCY.equals(linkType)) {
            ensureNoCycle(fromId, toId);
        }
        ProjectLinkEntity link = new ProjectLinkEntity();
        link.setFromProjectId(fromId);
        link.setToProjectId(toId);
        link.setLinkType(linkType);
        try {
            return toResponse(links.saveAndFlush(link));
        } catch (DataIntegrityViolationException ex) {
            if (selfLinkConstraint(ex)) {
                throw badRequest("SELF_LINK", "A project cannot link to itself");
            }
            if (duplicateLinkConstraint(ex)) {
                throw conflict();
            }
            throw ex;
        }
    }

    @Override
    public void remove(UUID projectId, UUID linkId) {
        requireProject(projectId);
        ProjectLinkEntity link = links
                .findById(linkId)
                .orElseThrow(() -> new DomainException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Project link not found"));
        if (!projectId.equals(link.getFromProjectId()) && !projectId.equals(link.getToProjectId())) {
            throw new DomainException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Project link not found");
        }
        links.delete(link);
    }

    private void ensureNoCycle(UUID fromId, UUID toId) {
        Map<UUID, List<UUID>> outgoing = new HashMap<>();
        for (ProjectLinkEntity link : links.findByLinkType(ProjectLinkTypes.DEPENDENCY)) {
            outgoing.computeIfAbsent(link.getFromProjectId(), key -> new ArrayList<>()).add(link.getToProjectId());
        }
        if (reaches(toId, fromId, outgoing)) {
            throw badRequest("DEPENDENCY_CYCLE", "Dependency cycle is not allowed");
        }
    }

    private static boolean reaches(UUID start, UUID target, Map<UUID, List<UUID>> outgoing) {
        Set<UUID> seen = new HashSet<>();
        ArrayDeque<UUID> stack = new ArrayDeque<>();
        stack.push(start);
        while (!stack.isEmpty()) {
            UUID current = stack.pop();
            if (!seen.add(current)) {
                continue;
            }
            if (current.equals(target)) {
                return true;
            }
            List<UUID> next = outgoing.getOrDefault(current, List.of());
            for (UUID step : next) {
                stack.push(step);
            }
        }
        return false;
    }

    private void requireProject(UUID projectId) {
        if (projectId == null || projects.findById(projectId).isEmpty()) {
            throw new DomainException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Project not found");
        }
    }

    private static String normalizeType(String raw) {
        if (raw == null || raw.isBlank()) {
            throw badRequest("UNKNOWN_LINK_TYPE", "Link type is required");
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        if (!ProjectLinkTypes.ALL.contains(normalized)) {
            throw badRequest("UNKNOWN_LINK_TYPE", "Link type must be DEPENDENCY or MUTUAL_EXCLUSION");
        }
        return normalized;
    }

    private static ProjectLinkResponse toResponse(ProjectLinkEntity link) {
        return new ProjectLinkResponse(
                link.getId(),
                link.getFromProjectId(),
                link.getToProjectId(),
                link.getLinkType(),
                link.getCreatedAt());
    }

    private static boolean duplicateLinkConstraint(DataIntegrityViolationException ex) {
        return chainContains(ex, "uk_project_links_from_to_type");
    }

    private static boolean selfLinkConstraint(DataIntegrityViolationException ex) {
        return chainContains(ex, "ck_project_links_not_self");
    }

    private static boolean chainContains(Throwable ex, String token) {
        Throwable current = ex;
        while (current != null) {
            String message = current.getMessage();
            if (message != null && message.contains(token)) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private static DomainException conflict() {
        return new DomainException(HttpStatus.CONFLICT, "DUPLICATE_LINK", "Project link already exists");
    }

    private static DomainException badRequest(String code, String message) {
        return new DomainException(HttpStatus.BAD_REQUEST, code, message);
    }
}
