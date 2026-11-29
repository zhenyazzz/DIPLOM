package com.portfolio.finance.parse;

import java.math.BigDecimal;
import java.util.UUID;

public record ParsedCashFlow(int rowNo, UUID projectId, int periodIndex, BigDecimal amount) {}
