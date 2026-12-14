package com.portfolio.domain.reference.support;

import java.util.Set;

public final class BudgetPeriodStatuses {

    public static final String DRAFT = "DRAFT";
    public static final String OPEN = "OPEN";
    public static final String CLOSED = "CLOSED";

    private static final Set<String> ALL = Set.of(DRAFT, OPEN, CLOSED);

    private BudgetPeriodStatuses() {}

    public static boolean allowed(String status) {
        return ALL.contains(status);
    }
}
