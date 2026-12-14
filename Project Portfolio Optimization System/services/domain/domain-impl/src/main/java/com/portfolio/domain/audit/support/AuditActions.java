package com.portfolio.domain.audit.support;

public final class AuditActions {

    public static final String PROJECT_SUBMITTED = "PROJECT_SUBMITTED";
    public static final String PROJECT_REVIEW_STARTED = "PROJECT_REVIEW_STARTED";
    public static final String PROJECT_EVALUATED = "PROJECT_EVALUATED";
    public static final String PROJECT_APPROVED = "PROJECT_APPROVED";
    public static final String PROJECT_RETURNED = "PROJECT_RETURNED";
    public static final String PROJECT_REJECTED = "PROJECT_REJECTED";
    public static final String PROJECT_ARCHIVED = "PROJECT_ARCHIVED";
    public static final String PROJECT_UNARCHIVED = "PROJECT_UNARCHIVED";
    public static final String MODEL_ACTIVATED = "MODEL_ACTIVATED";
    public static final String IMPORT_PUBLISHED = "IMPORT_PUBLISHED";
    public static final String RUN_STALE = "RUN_STALE";

    private AuditActions() {}
}
