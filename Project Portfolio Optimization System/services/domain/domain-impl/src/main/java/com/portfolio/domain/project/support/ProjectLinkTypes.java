package com.portfolio.domain.project.support;

import java.util.Set;

public final class ProjectLinkTypes {

    public static final String DEPENDENCY = "DEPENDENCY";
    public static final String MUTUAL_EXCLUSION = "MUTUAL_EXCLUSION";

    public static final Set<String> ALL = Set.of(DEPENDENCY, MUTUAL_EXCLUSION);

    private ProjectLinkTypes() {}
}
