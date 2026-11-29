package com.portfolio.calc.saw;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.portfolio.calc.binary.BinaryOptimizer;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class SawScorerTest {

    @Test
    void benefitAndCostCriteriaProduceWeightedScore() {
        List<SawScorer.Score> scores = SawScorer.score(
                List.of(
                        new SawScorer.Criterion("value", "MAX", "0.5"),
                        new SawScorer.Criterion("cost", "MIN", "0.5")),
                List.of(
                        new SawScorer.Alternative("a", List.of("10", "2")),
                        new SawScorer.Alternative("b", List.of("0", "8"))));

        assertThat(scores).hasSize(2);
        assertThat(scores.getFirst().id()).isEqualTo("a");
        assertThat(scores.getFirst().total()).isEqualByComparingTo("1.00000000");
        assertThat(scores.get(1).total()).isEqualByComparingTo("0.00000000");
    }

    @Test
    void rejectsWeightsThatDoNotSumToOne() {
        assertThatThrownBy(() -> SawScorer.score(
                        List.of(new SawScorer.Criterion("value", "MAX", "0.2")),
                        List.of(new SawScorer.Alternative("a", List.of("1")))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void mandatoryItemOverBudgetIsInfeasible() {
        BinaryOptimizer.Result result = BinaryOptimizer.optimize(
                new BigDecimal("10.0000"),
                List.of(new BinaryOptimizer.Item("a", new BigDecimal("1.00000000"), new BigDecimal("11.0000"), true, false)));

        assertThat(result.status()).isEqualTo(BinaryOptimizer.INFEASIBLE);
        assertThat(result.selectedIds()).isEmpty();
    }

    @Test
    void picksHigherScoreInsideBudget() {
        BinaryOptimizer.Result result = BinaryOptimizer.optimize(
                new BigDecimal("10.0000"),
                List.of(
                        new BinaryOptimizer.Item("cheap", new BigDecimal("6.00000000"), new BigDecimal("4.0000"), false, false),
                        new BinaryOptimizer.Item("rich", new BigDecimal("5.00000000"), new BigDecimal("6.0000"), false, false),
                        new BinaryOptimizer.Item("alone", new BigDecimal("9.00000000"), new BigDecimal("9.0000"), false, false)));

        assertThat(result.status()).isEqualTo(BinaryOptimizer.OPTIMAL);
        assertThat(result.selectedIds()).containsExactly("cheap", "rich");
        assertThat(result.budgetUsed()).isEqualByComparingTo("10.0000");
        assertThat(result.objective()).isEqualByComparingTo("11.00000000");
    }
}
