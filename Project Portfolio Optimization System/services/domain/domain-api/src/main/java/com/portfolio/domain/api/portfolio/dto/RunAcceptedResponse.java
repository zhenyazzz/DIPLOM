package com.portfolio.domain.api.portfolio.dto;

import java.util.UUID;

public record RunAcceptedResponse(UUID id, UUID scenarioId, String status) {}
