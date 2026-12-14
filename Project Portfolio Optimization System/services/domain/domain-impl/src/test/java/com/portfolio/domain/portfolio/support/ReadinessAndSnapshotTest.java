package com.portfolio.domain.portfolio.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.portfolio.domain.api.portfolio.dto.ReadinessResponse;
import com.portfolio.domain.error.DomainException;
import com.portfolio.domain.portfolio.support.ReadinessChecker.ReadinessCandidate;
import com.portfolio.domain.portfolio.support.ReadinessChecker.ReadinessInput;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReadinessAndSnapshotTest {

    private static final UUID PROJECT = UUID.fromString("00000000-0000-4000-8000-000000000611");

    @Test
    void readinessRejectsMandatoryOverBudgetAndMissingScore() {
        ReadinessResponse overBudget = ReadinessChecker.check(new ReadinessInput(
                "ACTIVE",
                BigDecimal.ONE,
                new BigDecimal("10.0000"),
                2,
                List.of(new ReadinessCandidate(
                        PROJECT, "MANDATORY", "SUBMITTED", new BigDecimal("20.0000"), new BigDecimal("0.5")))));
        assertThat(overBudget.ready()).isFalse();
        assertThat(overBudget.issues()).anySatisfy(issue -> assertThat(issue.code()).isEqualTo("MANDATORY_OVER_BUDGET"));

        ReadinessResponse missing = ReadinessChecker.check(new ReadinessInput(
                "ACTIVE",
                BigDecimal.ONE,
                new BigDecimal("100.0000"),
                null,
                List.of(new ReadinessCandidate(PROJECT, "CANDIDATE", "ARCHIVED", new BigDecimal("10.0000"), null))));
        assertThat(missing.issues()).extracting(issue -> issue.code())
                .contains("PROJECT_NOT_ELIGIBLE", "MISSING_SCORE");
    }

    @Test
    void contradictoryFlagsAreRejected() {
        assertThatThrownBy(() -> SelectionFlags.resolve("MANDATORY", false, true))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getCode()).isEqualTo("CONTRADICTORY_FLAGS"));
        assertThat(SelectionFlags.resolve(null, true, false)).isEqualTo("MANDATORY");
        assertThat(SelectionFlags.resolve("candidate", null, null)).isEqualTo("CANDIDATE");
    }

    @Test
    void snapshotHashIsStableAcrossKeyOrder() {
        Map<String, Object> first = new TreeMap<>();
        first.put("totalBudget", "10.0000");
        first.put("scenarioId", PROJECT.toString());
        Map<String, Object> second = new TreeMap<>();
        second.put("scenarioId", PROJECT.toString());
        second.put("totalBudget", "10.0000");
        String canonical = SnapshotCodec.canonical(first);
        assertThat(SnapshotCodec.sha256(canonical)).isEqualTo(SnapshotCodec.sha256(SnapshotCodec.canonical(second)));
        assertThat(SnapshotCodec.sha256(canonical)).hasSize(64);
        assertThat(SnapshotCodec.canonical(SnapshotCodec.tree(first))).isEqualTo(canonical);
    }
}
