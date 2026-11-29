package com.portfolio.finance.npv;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * NPV = Σ CF_t / (1 + r)^t, t from 0. Explicit rate, {@link BigDecimal} only.
 * Excel NPV is not used: it discounts the first array value as t = 1.
 */
@Component
public class NpvCalculator {

    private static final int WORK_SCALE = 10;

    public BigDecimal npv(BigDecimal rate, List<CashFlowPoint> flows) {
        if (rate.compareTo(BigDecimal.ONE.negate()) <= 0) {
            throw new IllegalArgumentException("discount rate must be greater than -1");
        }
        BigDecimal base = BigDecimal.ONE.add(rate);
        BigDecimal sum = BigDecimal.ZERO;
        for (CashFlowPoint flow : flows) {
            BigDecimal factor = base.pow(flow.periodIndex());
            sum = sum.add(flow.amount().divide(factor, WORK_SCALE, RoundingMode.HALF_UP));
        }
        return sum.setScale(4, RoundingMode.HALF_UP);
    }

    public record CashFlowPoint(int periodIndex, BigDecimal amount) {}
}
