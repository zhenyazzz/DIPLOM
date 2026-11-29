package com.portfolio.finance.api.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record ProjectCashFlowResponse(UUID projectId, BigDecimal npv, List<CashFlowResponse> cashFlows) {}
