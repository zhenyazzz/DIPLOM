package com.portfolio.domain.portfolio.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.portfolio.domain.portfolio.support.RunVerifier.CandidateView;
import com.portfolio.domain.portfolio.support.RunVerifier.LinkView;
import com.portfolio.domain.portfolio.support.RunVerifier.Verification;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RunVerifierTest {

    private static final UUID MANDATORY = UUID.fromString("00000000-0000-4000-8000-000000000613");
    private static final UUID OPTIONAL = UUID.fromString("00000000-0000-4000-8000-000000000611");
    private static final UUID FORBIDDEN = UUID.fromString("00000000-0000-4000-8000-000000000615");
    private static final UUID OTHER = UUID.fromString("00000000-0000-4000-8000-000000000617");

    @Test
    void acceptsOptimalSelectionInsideBudget() {
        Verification result = RunVerifier.verify(
                new BigDecimal("5000000.0000"),
                3,
                candidates(),
                List.of(),
                "OPTIMAL",
                List.of(MANDATORY.toString(), OPTIONAL.toString()),
                new BigDecimal("4250000.0000"));

        assertThat(result.runStatus()).isEqualTo("OPTIMAL");
        assertThat(result.errorCode()).isNull();
        assertThat(result.budgetUsed()).isEqualByComparingTo("4250000.0000");
        assertThat(result.items()).anySatisfy(item -> {
            assertThat(item.projectId()).isEqualTo(FORBIDDEN);
            assertThat(item.selected()).isFalse();
            assertThat(item.reason()).isEqualTo("FORBIDDEN");
        });
    }

    @Test
    void rejectsForbiddenSelectionAndMissingMandatory() {
        Verification forbidden = RunVerifier.verify(
                new BigDecimal("5000000.0000"),
                null,
                candidates(),
                List.of(),
                "OPTIMAL",
                List.of(MANDATORY.toString(), FORBIDDEN.toString()),
                new BigDecimal("5850000.0000"));
        assertThat(forbidden.runStatus()).isEqualTo("FAILED");
        assertThat(forbidden.errorCode()).isEqualTo("FORBIDDEN_SELECTED");

        Verification missing = RunVerifier.verify(
                new BigDecimal("5000000.0000"),
                null,
                candidates(),
                List.of(),
                "OPTIMAL",
                List.of(OPTIONAL.toString()),
                new BigDecimal("2500000.0000"));
        assertThat(missing.errorCode()).isEqualTo("MANDATORY_MISSING");
    }

    @Test
    void rejectsBudgetMismatchMaxProjectsDependencyAndMutex() {
        Verification mismatch = RunVerifier.verify(
                new BigDecimal("5000000.0000"),
                null,
                candidates(),
                List.of(),
                "OPTIMAL",
                List.of(MANDATORY.toString()),
                new BigDecimal("1.0000"));
        assertThat(mismatch.errorCode()).isEqualTo("BUDGET_MISMATCH");

        Verification cap = RunVerifier.verify(
                new BigDecimal("9000000.0000"),
                1,
                candidates(),
                List.of(),
                "OPTIMAL",
                List.of(MANDATORY.toString(), OPTIONAL.toString()),
                new BigDecimal("4250000.0000"));
        assertThat(cap.errorCode()).isEqualTo("MAX_PROJECTS_EXCEEDED");

        Verification dependency = RunVerifier.verify(
                new BigDecimal("9000000.0000"),
                null,
                List.of(candidate(OPTIONAL, "CANDIDATE", "100.0000"), candidate(OTHER, "CANDIDATE", "50.0000")),
                List.of(new LinkView(OPTIONAL, OTHER, "DEPENDENCY")),
                "OPTIMAL",
                List.of(OPTIONAL.toString()),
                new BigDecimal("100.0000"));
        assertThat(dependency.errorCode()).isEqualTo("DEPENDENCY_VIOLATED");

        Verification mutex = RunVerifier.verify(
                new BigDecimal("9000000.0000"),
                null,
                List.of(candidate(OPTIONAL, "CANDIDATE", "100.0000"), candidate(OTHER, "CANDIDATE", "50.0000")),
                List.of(new LinkView(OPTIONAL, OTHER, "MUTUAL_EXCLUSION")),
                "OPTIMAL",
                List.of(OPTIONAL.toString(), OTHER.toString()),
                new BigDecimal("150.0000"));
        assertThat(mutex.errorCode()).isEqualTo("MUTEX_VIOLATED");
    }

    @Test
    void infeasibleClearsSelection() {
        Verification result = RunVerifier.verify(
                new BigDecimal("10.0000"),
                null,
                candidates(),
                List.of(),
                "INFEASIBLE",
                List.of(),
                BigDecimal.ZERO);
        assertThat(result.runStatus()).isEqualTo("INFEASIBLE");
        assertThat(result.items()).allSatisfy(item -> assertThat(item.selected()).isFalse());
    }

    private static List<CandidateView> candidates() {
        return List.of(
                candidate(MANDATORY, "MANDATORY", "1750000.0000"),
                candidate(OPTIONAL, "CANDIDATE", "2500000.0000"),
                candidate(FORBIDDEN, "FORBIDDEN", "4100000.0000"));
    }

    private static CandidateView candidate(UUID id, String flag, String cost) {
        return new CandidateView(id, flag, new BigDecimal("0.80000000"), new BigDecimal(cost));
    }
}
