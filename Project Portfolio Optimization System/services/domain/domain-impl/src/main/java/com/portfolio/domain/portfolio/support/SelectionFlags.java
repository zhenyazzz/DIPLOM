package com.portfolio.domain.portfolio.support;

import com.portfolio.domain.error.DomainException;
import java.util.Locale;

public final class SelectionFlags {

    public static final String CANDIDATE = "CANDIDATE";
    public static final String MANDATORY = "MANDATORY";
    public static final String FORBIDDEN = "FORBIDDEN";

    private SelectionFlags() {}

    public static String resolve(String selectionFlag, Boolean mandatory, Boolean forbidden) {
        boolean mandatoryOn = Boolean.TRUE.equals(mandatory);
        boolean forbiddenOn = Boolean.TRUE.equals(forbidden);
        if (mandatoryOn && forbiddenOn) {
            throw overlap();
        }
        if (selectionFlag != null && !selectionFlag.isBlank()) {
            String flag = selectionFlag.trim().toUpperCase(Locale.ROOT);
            if (!CANDIDATE.equals(flag) && !MANDATORY.equals(flag) && !FORBIDDEN.equals(flag)) {
                throw PortfolioExceptions.badRequest("INVALID_FLAG", "Selection flag is not supported");
            }
            if ((MANDATORY.equals(flag) && forbiddenOn) || (FORBIDDEN.equals(flag) && mandatoryOn)) {
                throw overlap();
            }
            if (mandatoryOn && !MANDATORY.equals(flag)) {
                throw overlap();
            }
            if (forbiddenOn && !FORBIDDEN.equals(flag)) {
                throw overlap();
            }
            return flag;
        }
        if (mandatoryOn) {
            return MANDATORY;
        }
        if (forbiddenOn) {
            return FORBIDDEN;
        }
        return CANDIDATE;
    }

    private static DomainException overlap() {
        return PortfolioExceptions.badRequest(
                "CONTRADICTORY_FLAGS", "A project cannot be both mandatory and forbidden");
    }
}
