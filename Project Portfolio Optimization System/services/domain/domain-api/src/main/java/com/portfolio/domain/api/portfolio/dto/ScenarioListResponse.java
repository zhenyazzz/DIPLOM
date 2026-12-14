package com.portfolio.domain.api.portfolio.dto;

import java.util.List;

public record ScenarioListResponse(List<ScenarioResponse> items, long totalCount) {}
