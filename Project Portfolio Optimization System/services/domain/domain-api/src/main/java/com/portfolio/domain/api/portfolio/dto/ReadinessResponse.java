package com.portfolio.domain.api.portfolio.dto;

import java.util.List;

public record ReadinessResponse(boolean ready, List<ReadinessIssueResponse> issues) {}
