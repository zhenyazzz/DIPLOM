package com.portfolio.domain.portfolio.support;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class PortfolioMoney {

    public static final int MONEY_SCALE = 4;
    public static final int SCORE_SCALE = 8;

    private PortfolioMoney() {}

    public static BigDecimal money(BigDecimal value) {
        if (value == null || value.signum() < 0) {
            throw PortfolioExceptions.badRequest("INVALID_BUDGET", "Amount must be greater than or equal to 0");
        }
        if (value.stripTrailingZeros().scale() > MONEY_SCALE) {
            throw PortfolioExceptions.badRequest("INVALID_BUDGET", "Amount must have at most 4 decimal places");
        }
        return value.setScale(MONEY_SCALE, RoundingMode.UNNECESSARY);
    }

    public static BigDecimal score(BigDecimal value) {
        if (value == null) {
            return BigDecimal.ZERO.setScale(SCORE_SCALE, RoundingMode.UNNECESSARY);
        }
        if (value.signum() < 0) {
            throw PortfolioExceptions.badRequest("INVALID_SCORE", "Score must be greater than or equal to 0");
        }
        return value.setScale(SCORE_SCALE, RoundingMode.HALF_UP);
    }

    public static BigDecimal zeroMoney() {
        return BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.UNNECESSARY);
    }
}
