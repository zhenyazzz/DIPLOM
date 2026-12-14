package com.portfolio.calc.binary;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class BinaryOptimizer {

    public static final String OPTIMAL = "OPTIMAL";
    public static final String INFEASIBLE = "INFEASIBLE";

    private static final int MONEY_SCALE = 4;
    private static final int SCORE_SCALE = 8;
    private static final int MAX_ITEMS = 40;
    private static final int MAX_CONSTRAINED_OPTIONAL = 20;

    private BinaryOptimizer() {}

    public static Result optimize(BigDecimal budget, List<Item> items) {
        return optimize(budget, items, null, List.of());
    }

    public static Result optimize(BigDecimal budget, List<Item> items, Integer maxProjects, List<Link> links) {
        if (budget == null || budget.signum() < 0) {
            throw new IllegalArgumentException("Budget must be greater than or equal to 0");
        }
        if (items == null) {
            throw new IllegalArgumentException("Items are required");
        }
        List<Link> constraints = links == null ? List.of() : List.copyOf(links);
        boolean constrained = maxProjects != null || !constraints.isEmpty();
        List<Scaled> mandatory = new ArrayList<>();
        List<Scaled> optional = new ArrayList<>();
        for (Item item : items) {
            if (item.id() == null || item.id().isBlank()) {
                throw new IllegalArgumentException("Item id is required");
            }
            if (item.mandatory() && item.forbidden()) {
                throw new IllegalArgumentException("Item cannot be both mandatory and forbidden");
            }
            Scaled scaled = new Scaled(item.id(), scale(item.score(), SCORE_SCALE, "score"), scale(item.cost(), MONEY_SCALE, "cost"));
            if (scaled.cost() < 0 || scaled.score() < 0) {
                throw new IllegalArgumentException("Score and cost must be greater than or equal to 0");
            }
            if (item.forbidden()) {
                continue;
            }
            if (item.mandatory()) {
                mandatory.add(scaled);
            } else {
                optional.add(scaled);
            }
        }
        if (optional.size() > MAX_ITEMS) {
            throw new IllegalArgumentException("At most " + MAX_ITEMS + " optional items are supported");
        }
        if (constrained && optional.size() > MAX_CONSTRAINED_OPTIONAL) {
            throw new IllegalArgumentException(
                    "At most " + MAX_CONSTRAINED_OPTIONAL + " optional items are supported with link or maxProjects constraints");
        }
        long budgetUnits = scale(budget, MONEY_SCALE, "budget");
        long mandatoryCost = mandatory.stream().mapToLong(Scaled::cost).sum();
        long mandatoryScore = mandatory.stream().mapToLong(Scaled::score).sum();
        Set<String> mandatoryIds = new HashSet<>();
        mandatory.forEach(item -> mandatoryIds.add(item.id()));
        if (mandatoryCost > budgetUnits || !feasible(mandatoryIds, maxProjects, constraints)) {
            return infeasible();
        }
        Selection best = constrained
                ? exhaustive(optional, budgetUnits - mandatoryCost, mandatoryIds, maxProjects, constraints)
                : meetInTheMiddle(optional, budgetUnits - mandatoryCost);
        if (best == null) {
            return infeasible();
        }
        List<String> selected = new ArrayList<>();
        mandatory.forEach(item -> selected.add(item.id()));
        selected.addAll(best.ids());
        return new Result(
                OPTIMAL,
                unscale(mandatoryScore + best.score(), SCORE_SCALE),
                unscale(mandatoryCost + best.cost(), MONEY_SCALE),
                List.copyOf(selected));
    }

    private static Result infeasible() {
        return new Result(INFEASIBLE, BigDecimal.ZERO.setScale(SCORE_SCALE), BigDecimal.ZERO.setScale(MONEY_SCALE), List.of());
    }

    private static Selection exhaustive(
            List<Scaled> optional,
            long budget,
            Set<String> mandatoryIds,
            Integer maxProjects,
            List<Link> links) {
        int count = 1 << optional.size();
        Selection best = null;
        for (int mask = 0; mask < count; mask++) {
            long cost = 0;
            long score = 0;
            List<String> ids = new ArrayList<>();
            Set<String> selected = new HashSet<>(mandatoryIds);
            boolean overBudget = false;
            for (int bit = 0; bit < optional.size(); bit++) {
                if ((mask & (1 << bit)) == 0) {
                    continue;
                }
                Scaled item = optional.get(bit);
                cost += item.cost();
                if (cost > budget) {
                    overBudget = true;
                    break;
                }
                score += item.score();
                ids.add(item.id());
                selected.add(item.id());
            }
            if (overBudget || !feasible(selected, maxProjects, links)) {
                continue;
            }
            if (best == null || score > best.score() || (score == best.score() && cost < best.cost())) {
                best = new Selection(score, cost, ids);
            }
        }
        return best;
    }

    private static Selection meetInTheMiddle(List<Scaled> optional, long budget) {
        int mid = optional.size() / 2;
        List<Scaled> leftItems = optional.subList(0, mid);
        List<Scaled> rightItems = optional.subList(mid, optional.size());
        List<Candidate> left = enumerate(leftItems);
        List<Candidate> right = enumerate(rightItems);
        right.sort(Comparator.comparingLong(Candidate::cost));
        long[] bestAtCost = new long[right.size()];
        long running = Long.MIN_VALUE;
        for (int i = 0; i < right.size(); i++) {
            running = Math.max(running, right.get(i).score());
            bestAtCost[i] = running;
        }
        Selection best = new Selection(0, 0, List.of());
        for (Candidate candidate : left) {
            if (candidate.cost() > budget) {
                continue;
            }
            int index = rightmostAffordable(right, budget - candidate.cost());
            long score = candidate.score();
            List<String> ids = new ArrayList<>(candidate.ids());
            long cost = candidate.cost();
            if (index >= 0) {
                Candidate match = bestCandidateAtOrBefore(right, index, bestAtCost[index]);
                score += match.score();
                cost += match.cost();
                ids.addAll(match.ids());
            }
            if (score > best.score() || (score == best.score() && cost < best.cost())) {
                best = new Selection(score, cost, ids);
            }
        }
        return best;
    }

    private static boolean feasible(Set<String> selected, Integer maxProjects, List<Link> links) {
        if (maxProjects != null && selected.size() > maxProjects) {
            return false;
        }
        for (Link link : links) {
            if (link == null || link.fromId() == null || link.toId() == null || link.type() == null) {
                continue;
            }
            boolean fromSelected = selected.contains(link.fromId());
            boolean toSelected = selected.contains(link.toId());
            if ("DEPENDENCY".equals(link.type()) && fromSelected && !toSelected) {
                return false;
            }
            if ("MUTUAL_EXCLUSION".equals(link.type()) && fromSelected && toSelected) {
                return false;
            }
        }
        return true;
    }

    private static Candidate bestCandidateAtOrBefore(List<Candidate> right, int index, long targetScore) {
        Candidate match = right.get(index);
        for (int i = index; i >= 0; i--) {
            if (right.get(i).score() == targetScore) {
                match = right.get(i);
            }
        }
        return match;
    }

    private static int rightmostAffordable(List<Candidate> right, long budget) {
        int low = 0;
        int high = right.size() - 1;
        int found = -1;
        while (low <= high) {
            int middle = (low + high) >>> 1;
            if (right.get(middle).cost() <= budget) {
                found = middle;
                low = middle + 1;
            } else {
                high = middle - 1;
            }
        }
        return found;
    }

    private static List<Candidate> enumerate(List<Scaled> items) {
        int count = 1 << items.size();
        List<Candidate> all = new ArrayList<>(count);
        for (int mask = 0; mask < count; mask++) {
            long cost = 0;
            long score = 0;
            List<String> ids = new ArrayList<>();
            for (int bit = 0; bit < items.size(); bit++) {
                if ((mask & (1 << bit)) != 0) {
                    Scaled item = items.get(bit);
                    cost += item.cost();
                    score += item.score();
                    ids.add(item.id());
                }
            }
            all.add(new Candidate(cost, score, ids));
        }
        return all;
    }

    private static long scale(BigDecimal value, int scale, String name) {
        if (value == null) {
            throw new IllegalArgumentException(name + " is required");
        }
        try {
            return value.setScale(scale, RoundingMode.UNNECESSARY).movePointRight(scale).longValueExact();
        } catch (ArithmeticException ex) {
            throw new IllegalArgumentException(name + " scale is too fine");
        }
    }

    private static BigDecimal unscale(long value, int scale) {
        return BigDecimal.valueOf(value, scale);
    }

    public record Item(String id, BigDecimal score, BigDecimal cost, boolean mandatory, boolean forbidden) {}

    public record Link(String fromId, String toId, String type) {}

    public record Result(String status, BigDecimal objective, BigDecimal budgetUsed, List<String> selectedIds) {}

    private record Scaled(String id, long score, long cost) {}

    private record Candidate(long cost, long score, List<String> ids) {}

    private record Selection(long score, long cost, List<String> ids) {}
}
