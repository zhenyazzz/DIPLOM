package com.portfolio.finance.parse;

import java.util.List;

public record ParseResult(int dataRowCount, List<ParsedCashFlow> rows, List<RowError> errors, RowError fatal) {

    public static ParseResult fatal(RowError fatal) {
        return new ParseResult(0, List.of(), List.of(), fatal);
    }

    public static ParseResult parsed(int dataRowCount, List<ParsedCashFlow> rows, List<RowError> errors) {
        return new ParseResult(dataRowCount, List.copyOf(rows), List.copyOf(errors), null);
    }

    public boolean failed() {
        return fatal != null || !errors.isEmpty();
    }
}
