package com.portfolio.finance.api.dto;

import java.math.BigDecimal;

public record CashFlowResponse(int periodIndex, BigDecimal amount) {}
