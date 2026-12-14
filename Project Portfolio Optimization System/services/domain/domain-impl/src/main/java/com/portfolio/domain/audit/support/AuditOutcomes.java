package com.portfolio.domain.audit.support;

import java.util.Set;

public final class AuditOutcomes {

    public static final String SUCCESS = "SUCCESS";
    public static final String DENIED = "DENIED";
    public static final String FAILED = "FAILED";
    public static final Set<String> ALLOWED = Set.of(SUCCESS, DENIED, FAILED);

    private AuditOutcomes() {}
}
