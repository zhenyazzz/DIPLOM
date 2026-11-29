package com.portfolio.finance.api.dto;

import java.util.UUID;

public record ImportErrorResponse(UUID id, Integer rowNo, String columnName, String code, String message) {}
