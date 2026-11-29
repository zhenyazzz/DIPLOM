package com.portfolio.calc.saw;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

public final class SawScorer {

    private static final BigDecimal WEIGHT_TOLERANCE = new BigDecimal("0.000001");
    private static final int SCALE = 8;

    private SawScorer() {}

    public static List<Score> score(List<Criterion> criteria, List<Alternative> alternatives) {
        if (criteria == null || criteria.isEmpty()) {
            throw new IllegalArgumentException("At least one criterion is required");
        }
        if (alternatives == null || alternatives.isEmpty()) {
            throw new IllegalArgumentException("At least one alternative is required");
        }
        BigDecimal weightSum = BigDecimal.ZERO;
        boolean[] maximize = new boolean[criteria.size()];
        BigDecimal[] weights = new BigDecimal[criteria.size()];
        for (int i = 0; i < criteria.size(); i++) {
            Criterion criterion = criteria.get(i);
            if (criterion.code() == null || criterion.code().isBlank()) {
                throw new IllegalArgumentException("Criterion code is required");
            }
            String direction = criterion.direction() == null ? "" : criterion.direction().trim().toUpperCase();
            if (!"MAX".equals(direction) && !"MIN".equals(direction)) {
                throw new IllegalArgumentException("Criterion direction must be MAX or MIN");
            }
            maximize[i] = "MAX".equals(direction);
            weights[i] = requiredDecimal(criterion.weight(), "weight");
            if (weights[i].signum() < 0) {
                throw new IllegalArgumentException("Weight must be greater than or equal to 0");
            }
            weightSum = weightSum.add(weights[i]);
        }
        if (weightSum.subtract(BigDecimal.ONE).abs().compareTo(WEIGHT_TOLERANCE) > 0) {
            throw new IllegalArgumentException("Weights must sum to 1");
        }

        BigDecimal[][] values = new BigDecimal[alternatives.size()][criteria.size()];
        for (int row = 0; row < alternatives.size(); row++) {
            Alternative alternative = alternatives.get(row);
            if (alternative.id() == null || alternative.id().isBlank()) {
                throw new IllegalArgumentException("Alternative id is required");
            }
            if (alternative.values() == null || alternative.values().size() != criteria.size()) {
                throw new IllegalArgumentException("Each alternative must provide a value for every criterion");
            }
            for (int column = 0; column < criteria.size(); column++) {
                values[row][column] = requiredDecimal(alternative.values().get(column), "value");
            }
        }

        BigDecimal[] min = new BigDecimal[criteria.size()];
        BigDecimal[] max = new BigDecimal[criteria.size()];
        for (int column = 0; column < criteria.size(); column++) {
            min[column] = values[0][column];
            max[column] = values[0][column];
            for (int row = 1; row < alternatives.size(); row++) {
                if (values[row][column].compareTo(min[column]) < 0) {
                    min[column] = values[row][column];
                }
                if (values[row][column].compareTo(max[column]) > 0) {
                    max[column] = values[row][column];
                }
            }
        }

        List<Score> scores = new ArrayList<>();
        for (int row = 0; row < alternatives.size(); row++) {
            BigDecimal total = BigDecimal.ZERO;
            List<BigDecimal> contributions = new ArrayList<>();
            for (int column = 0; column < criteria.size(); column++) {
                BigDecimal normalized = normalize(values[row][column], min[column], max[column], maximize[column]);
                BigDecimal contribution = normalized.multiply(weights[column]).setScale(SCALE, RoundingMode.HALF_UP);
                contributions.add(contribution);
                total = total.add(contribution);
            }
            scores.add(new Score(alternatives.get(row).id(), total.setScale(SCALE, RoundingMode.HALF_UP), contributions));
        }
        return List.copyOf(scores);
    }

    private static BigDecimal normalize(BigDecimal value, BigDecimal min, BigDecimal max, boolean maximize) {
        if (max.compareTo(min) == 0) {
            return BigDecimal.ONE;
        }
        BigDecimal span = max.subtract(min);
        BigDecimal raw = maximize ? value.subtract(min) : max.subtract(value);
        return raw.divide(span, SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal requiredDecimal(String raw, String name) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException(name + " is required");
        }
        try {
            return new BigDecimal(raw.trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(name + " is not a decimal");
        }
    }

    public record Criterion(String code, String direction, String weight) {}

    public record Alternative(String id, List<String> values) {}

    public record Score(String id, BigDecimal total, List<BigDecimal> contributions) {}
}
