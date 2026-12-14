package com.portfolio.gateway.catalog.service;

import com.portfolio.gateway.catalog.exception.CatalogValidationException;
import com.portfolio.gateway.catalog.exception.InvalidProjectIdException;
import com.portfolio.gateway.catalog.exception.ProjectNotFoundException;
import com.portfolio.gateway.catalog.model.DepartmentBudgetStat;
import com.portfolio.gateway.catalog.model.GoalContributionCard;
import com.portfolio.gateway.catalog.model.ParticipantCard;
import com.portfolio.gateway.catalog.model.ProjectCard;
import com.portfolio.gateway.catalog.model.ProjectRegistryStats;
import com.portfolio.gateway.catalog.model.ProjectSnapshot;
import com.portfolio.gateway.catalog.model.ProjectStatus;
import com.portfolio.gateway.catalog.model.StatusCount;
import com.portfolio.gateway.catalog.port.DomainProjectCatalog;
import com.portfolio.gateway.catalog.port.ParticipantDirectory;
import com.portfolio.gateway.catalog.query.ProjectFilter;
import com.portfolio.gateway.catalog.query.ProjectSort;
import com.portfolio.gateway.catalog.query.SortDirection;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PortfolioQueryService {

    private final DomainProjectCatalog projects;
    private final ParticipantDirectory participants;

    public ProjectCard project(String rawId) {
        UUID id = parseId(rawId);
        ProjectSnapshot snapshot = projects
                .findById(id)
                .orElseThrow(() -> new ProjectNotFoundException(id));
        return toCard(snapshot);
    }

    public List<ProjectCard> projects(ProjectFilter filter, ProjectSort sort, String q, Integer page, Integer size) {
        List<ProjectCard> found = projects.findAll(filter).stream()
                .map(this::toCard)
                .filter(card -> matchesQuery(card, q))
                .sorted(comparator(sort))
                .toList();
        return slice(found, page, size);
    }

    public ProjectRegistryStats projectRegistryStats(ProjectFilter filter, String q) {
        if (q == null || q.isBlank()) {
            return projects.stats(filter);
        }
        List<ProjectCard> found = projects.findAll(filter).stream()
                .map(this::toCard)
                .filter(card -> matchesQuery(card, q))
                .toList();
        Map<ProjectStatus, Integer> counts = new EnumMap<>(ProjectStatus.class);
        Map<String, BigDecimal> budgets = new LinkedHashMap<>();
        BigDecimal total = BigDecimal.ZERO;
        for (ProjectCard card : found) {
            counts.merge(card.status(), 1, Integer::sum);
            BigDecimal budget = new BigDecimal(card.requestedBudget());
            total = total.add(budget);
            budgets.merge(card.department().code(), budget, BigDecimal::add);
        }
        List<StatusCount> byStatus = counts.entrySet().stream()
                .map(entry -> new StatusCount(entry.getKey(), entry.getValue()))
                .toList();
        List<DepartmentBudgetStat> byDepartment = budgets.entrySet().stream()
                .map(entry -> new DepartmentBudgetStat(entry.getKey(), entry.getValue().toPlainString()))
                .toList();
        return new ProjectRegistryStats(found.size(), byStatus, total.toPlainString(), byDepartment);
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

    private static boolean matchesQuery(ProjectCard card, String q) {
        if (q == null || q.isBlank()) {
            return true;
        }
        String needle = q.trim().toLowerCase(Locale.ROOT);
        return contains(card.code(), needle) || contains(card.title(), needle);
    }

    private static boolean contains(String value, String needle) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(needle);
    }

    private static List<ProjectCard> slice(List<ProjectCard> found, Integer page, Integer size) {
        if (page == null && size == null) {
            return found;
        }
        int resolvedPage = page == null ? 0 : page;
        int resolvedSize = size == null ? 20 : size;
        if (resolvedPage < 0) {
            throw new CatalogValidationException("BAD_REQUEST: Page must be zero or greater");
        }
        if (resolvedSize < 1 || resolvedSize > 200) {
            throw new CatalogValidationException("BAD_REQUEST: Size must be between 1 and 200");
        }
        long from = (long) resolvedPage * resolvedSize;
        if (from >= found.size()) {
            return List.of();
        }
        int start = (int) from;
        int end = (int) Math.min(from + resolvedSize, found.size());
        return found.subList(start, end).stream().toList();
    }

    private static Comparator<ProjectCard> comparator(ProjectSort sort) {
        if (sort == null || sort.field() == null) {
            return Comparator.comparing(ProjectCard::code);
        }
        Comparator<ProjectCard> comparator = switch (sort.field()) {
            case CODE -> Comparator.comparing(ProjectCard::code);
            case TITLE -> Comparator.comparing(ProjectCard::title);
            case REQUESTED_BUDGET -> Comparator.comparing(card -> new BigDecimal(card.requestedBudget()));
            case STATUS -> Comparator.comparing(card -> card.status().name());
        };
        if (sort.direction() == SortDirection.DESC) {
            return comparator.reversed();
        }
        return comparator;
    }

    private static UUID parseId(String rawId) {
        try {
            return UUID.fromString(rawId);
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw new InvalidProjectIdException();
        }
    }
}
