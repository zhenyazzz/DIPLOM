package com.portfolio.domain.api.portfolio.dto;

public record UpdateScenarioItemRequest(
        String selectionFlag,
        Boolean mandatory,
        Boolean forbidden) {}
