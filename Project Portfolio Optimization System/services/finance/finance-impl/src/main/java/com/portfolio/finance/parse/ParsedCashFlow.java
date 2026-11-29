package com.portfolio.finance.parse;

import java.math.BigDecimal;

/** One CSV row before project_code is resolved to domain UUID. */
public record ParsedCashFlow(int rowNo, String projectCode, int periodIndex, BigDecimal amount) {}
