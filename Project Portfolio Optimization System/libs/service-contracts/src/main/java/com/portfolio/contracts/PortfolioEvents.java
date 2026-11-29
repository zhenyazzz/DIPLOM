package com.portfolio.contracts;

public final class PortfolioEvents {

    public static final String INITIATIVE_REGISTERED = "INITIATIVE_REGISTERED";
    public static final String INITIATIVE_SUBMITTED = "INITIATIVE_SUBMITTED";
    public static final String INITIATIVE_REVIEW_STARTED = "INITIATIVE_REVIEW_STARTED";
    public static final String INITIATIVE_EVALUATED = "INITIATIVE_EVALUATED";
    public static final String INITIATIVE_APPROVED = "INITIATIVE_APPROVED";
    public static final String INITIATIVE_RETURNED = "INITIATIVE_RETURNED";
    public static final String INITIATIVE_REJECTED = "INITIATIVE_REJECTED";
    public static final String INITIATIVE_ARCHIVED = "INITIATIVE_ARCHIVED";
    public static final String INITIATIVE_UNARCHIVED = "INITIATIVE_UNARCHIVED";

    public static final String IMPORT_PUBLISHED = "IMPORT_PUBLISHED";
    public static final String IMPORT_FAILED = "IMPORT_FAILED";
    public static final String RUN_COMPLETED = "RUN_COMPLETED";
    public static final String RUN_FAILED = "RUN_FAILED";
    public static final String RUN_STALE = "RUN_STALE";
    public static final String SCENARIO_APPROVED = "SCENARIO_APPROVED";
    public static final String SCENARIO_REJECTED = "SCENARIO_REJECTED";
    public static final String MODEL_ACTIVATED = "MODEL_ACTIVATED";

    private PortfolioEvents() {}
}
