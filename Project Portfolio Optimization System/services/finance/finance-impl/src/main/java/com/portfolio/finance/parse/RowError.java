package com.portfolio.finance.parse;

public record RowError(Integer rowNo, String columnName, String code, String message) {}
