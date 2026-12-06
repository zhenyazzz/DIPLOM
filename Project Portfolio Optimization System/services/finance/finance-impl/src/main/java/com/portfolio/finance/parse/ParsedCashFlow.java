package com.portfolio.finance.parse;

import java.math.BigDecimal;


public record ParsedCashFlow(int rowNo, String projectCode, int periodIndex, BigDecimal amount) {}
