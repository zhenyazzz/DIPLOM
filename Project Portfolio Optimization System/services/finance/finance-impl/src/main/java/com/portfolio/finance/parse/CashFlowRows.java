package com.portfolio.finance.parse;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class CashFlowRows {

    static final int MAX_ROWS = 10_000;
    private static final Set<String> HEADER = Set.of("project_code", "period_index", "amount");

    private CashFlowRows() {}

    static ParseResult parse(
            int headerRowNo,
            List<String> header,
            List<DataRow> data,
            String emptyDataMessage,
            String headerHint,
            String tooManyMessage) {
        Map<String, Integer> columns = new HashMap<>();
        for (String raw : header) {
            String name = raw.toLowerCase(Locale.ROOT);
            if (!HEADER.contains(name)) {
                return ParseResult.fatal(new RowError(headerRowNo, name, "BAD_HEADER", "Unexpected column: " + raw));
            }
            if (columns.put(name, columns.size()) != null) {
                return ParseResult.fatal(new RowError(headerRowNo, name, "BAD_HEADER", "Duplicate column: " + raw));
            }
        }
        if (!columns.keySet().equals(HEADER)) {
            return ParseResult.fatal(new RowError(headerRowNo, null, "BAD_HEADER", headerHint));
        }
        int dataRows = data.size();
        if (dataRows == 0) {
            return ParseResult.fatal(new RowError(null, null, "EMPTY_IMPORT", emptyDataMessage));
        }
        if (dataRows > MAX_ROWS) {
            return ParseResult.fatal(new RowError(null, null, "TOO_MANY_ROWS", tooManyMessage));
        }
        Map<String, Integer> index = new HashMap<>();
        for (int i = 0; i < header.size(); i++) {
            index.put(header.get(i).toLowerCase(Locale.ROOT), i);
        }
        List<ParsedCashFlow> rows = new ArrayList<>();
        List<RowError> errors = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (DataRow row : data) {
            if (row.broken() != null) {
                errors.add(new RowError(row.rowNo(), null, "BAD_ROW", row.broken()));
                continue;
            }
            if (row.cells().size() != HEADER.size()) {
                errors.add(new RowError(row.rowNo(), null, "ROW_COLUMN_COUNT", "Expected 3 columns"));
                continue;
            }
            ParsedCashFlow flow = readRow(row.rowNo(), row.cells(), index, errors);
            if (flow == null) {
                continue;
            }
            String key = flow.projectCode().toUpperCase(Locale.ROOT) + "#" + flow.periodIndex();
            if (!seen.add(key)) {
                errors.add(new RowError(
                        row.rowNo(),
                        "period_index",
                        "DUPLICATE_PERIOD",
                        "Duplicate project and period"));
                continue;
            }
            rows.add(flow);
        }
        return ParseResult.parsed(dataRows, rows, errors);
    }

    private static ParsedCashFlow readRow(
            int rowNo, List<String> fields, Map<String, Integer> index, List<RowError> errors) {
        String projectRaw = fields.get(index.get("project_code"));
        String periodRaw = fields.get(index.get("period_index"));
        String amountRaw = fields.get(index.get("amount"));
        boolean broken = false;
        String projectCode = null;
        if (projectRaw.isBlank()) {
            errors.add(new RowError(rowNo, "project_code", "MISSING_VALUE", "project_code is required"));
            broken = true;
        } else {
            projectCode = projectRaw.trim();
            if (projectCode.length() > 50) {
                errors.add(new RowError(rowNo, "project_code", "INVALID_PROJECT_CODE", "project_code is too long"));
                broken = true;
            }
        }
        Integer period = null;
        if (periodRaw.isBlank()) {
            errors.add(new RowError(rowNo, "period_index", "MISSING_VALUE", "period_index is required"));
            broken = true;
        } else {
            try {
                period = Integer.valueOf(periodRaw);
                if (period < 0) {
                    errors.add(new RowError(rowNo, "period_index", "INVALID_PERIOD", "period_index must be >= 0"));
                    broken = true;
                }
            } catch (NumberFormatException ex) {
                errors.add(new RowError(rowNo, "period_index", "INVALID_PERIOD", "period_index is not an integer"));
                broken = true;
            }
        }
        BigDecimal amount = null;
        if (amountRaw.isBlank()) {
            errors.add(new RowError(rowNo, "amount", "MISSING_VALUE", "amount is required"));
            broken = true;
        } else {
            try {
                amount = money(amountRaw);
            } catch (FinanceAmountException ex) {
                errors.add(new RowError(rowNo, "amount", ex.code, ex.getMessage()));
                broken = true;
            }
        }
        if (broken) {
            return null;
        }
        return new ParsedCashFlow(rowNo, projectCode, period, amount);
    }

    private static BigDecimal money(String raw) {
        BigDecimal value;
        try {
            value = new BigDecimal(raw);
        } catch (NumberFormatException ex) {
            throw new FinanceAmountException("INVALID_AMOUNT", "amount is not a decimal");
        }
        value = value.stripTrailingZeros();
        if (value.scale() < 0) {
            value = value.setScale(0);
        }
        if (value.scale() > 4) {
            throw new FinanceAmountException("AMOUNT_SCALE", "amount allows at most 4 decimal places");
        }
        if (value.precision() - value.scale() > 15) {
            throw new FinanceAmountException("AMOUNT_PRECISION", "amount exceeds numeric(19,4)");
        }
        return value.setScale(4);
    }

    record DataRow(int rowNo, List<String> cells, String broken) {

        DataRow {
            cells = List.copyOf(cells);
        }

        DataRow(int rowNo, List<String> cells) {
            this(rowNo, cells, null);
        }
    }

    private static final class FinanceAmountException extends RuntimeException {
        private final String code;

        private FinanceAmountException(String code, String message) {
            super(message);
            this.code = code;
        }
    }
}
