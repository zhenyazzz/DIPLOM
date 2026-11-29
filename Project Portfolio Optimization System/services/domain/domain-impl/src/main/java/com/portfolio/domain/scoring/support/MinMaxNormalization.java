package com.portfolio.domain.scoring.support;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Min-max term stored in {@code criterion_contributions.normalized}. Same scale as calc SAW
 * (8, half up). When min equals max every alternative normalizes to 1. Calc returns only the
 * weighted contribution, so domain fills this term from the same matrix it sent.
 */
public final class MinMaxNormalization {

    static final int SCALE = 8;

    private MinMaxNormalization() {}

    public static List<List<BigDecimal>> normalize(List<List<BigDecimal>> matrix, List<Boolean> maximize) {
        if (matrix.isEmpty()) {
            return List.of();
        }
        int columns = maximize.size();
        BigDecimal[] min = new BigDecimal[columns];
        BigDecimal[] max = new BigDecimal[columns];
        for (int column = 0; column < columns; column++) {
            min[column] = matrix.get(0).get(column);
            max[column] = matrix.get(0).get(column);
            for (List<BigDecimal> row : matrix) {
                BigDecimal value = row.get(column);
                if (value.compareTo(min[column]) < 0) {
                    min[column] = value;
                }
                if (value.compareTo(max[column]) > 0) {
                    max[column] = value;
                }
            }
        }
        List<List<BigDecimal>> normalized = new ArrayList<>();
        for (List<BigDecimal> row : matrix) {
            List<BigDecimal> terms = new ArrayList<>();
            for (int column = 0; column < columns; column++) {
                terms.add(normalize(row.get(column), min[column], max[column], maximize.get(column)));
            }
            normalized.add(List.copyOf(terms));
        }
        return normalized;
    }

    private static BigDecimal normalize(BigDecimal value, BigDecimal min, BigDecimal max, boolean maximize) {
        if (max.compareTo(min) == 0) {
            return BigDecimal.ONE;
        }
        BigDecimal span = max.subtract(min);
        BigDecimal raw = maximize ? value.subtract(min) : max.subtract(value);
        return raw.divide(span, SCALE, RoundingMode.HALF_UP);
    }
}
