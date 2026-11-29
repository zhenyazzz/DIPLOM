package com.portfolio.finance.npv;

import static org.assertj.core.api.Assertions.assertThat;

import com.portfolio.finance.npv.NpvCalculator.CashFlowPoint;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class NpvCalculatorTest {

    private final NpvCalculator calculator = new NpvCalculator();

    @Test
    void discountsFromPeriodZero() {
        BigDecimal npv = calculator.npv(new BigDecimal("0.10"), List.of(
                new CashFlowPoint(0, new BigDecimal("-100.0000")),
                new CashFlowPoint(1, new BigDecimal("110.0000"))));

        assertThat(npv).isEqualByComparingTo("0.0000");
    }

    @Test
    void sumsLaterPeriodsAtTheExplicitRate() {
        BigDecimal npv = calculator.npv(new BigDecimal("0.10"), List.of(
                new CashFlowPoint(0, new BigDecimal("-100.0000")),
                new CashFlowPoint(1, new BigDecimal("60.0000")),
                new CashFlowPoint(2, new BigDecimal("60.0000"))));

        assertThat(npv).isEqualByComparingTo("4.1322");
    }
}
