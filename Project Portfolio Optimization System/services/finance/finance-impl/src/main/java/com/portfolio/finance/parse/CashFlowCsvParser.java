package com.portfolio.finance.parse;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * CSV of cash flows. Header is {@code project_id,period_index,amount}.
 * {@code project_id} is the domain project UUID (no FK). One currency, period index from 0.
 */
@Component
public class CashFlowCsvParser {

    static final int MAX_ROWS = 10_000;
    private static final Set<String> HEADER = Set.of("project_id", "period_index", "amount");

    public ParseResult parse(byte[] content) {
        String text = new String(content, java.nio.charset.StandardCharsets.UTF_8);
        if (text.startsWith("\uFEFF")) {
            text = text.substring(1);
        }
        List<String> lines = text.lines().map(String::strip).filter(line -> !line.isEmpty()).toList();
        if (lines.isEmpty()) {
            return ParseResult.fatal(new RowError(null, null, "EMPTY_IMPORT", "CSV is empty"));
        }
        List<String> header;
        try {
            header = split(lines.getFirst());
        } catch (IllegalArgumentException ex) {
            return ParseResult.fatal(new RowError(1, null, "BAD_HEADER", ex.getMessage()));
        }
        Map<String, Integer> columns = new HashMap<>();
        for (String raw : header) {
            String name = raw.toLowerCase(Locale.ROOT);
            if (!HEADER.contains(name)) {
                return ParseResult.fatal(new RowError(1, name, "BAD_HEADER", "Unexpected column: " + raw));
            }
            if (columns.put(name, columns.size()) != null) {
                return ParseResult.fatal(new RowError(1, name, "BAD_HEADER", "Duplicate column: " + raw));
            }
        }
        if (!columns.keySet().equals(HEADER)) {
            return ParseResult.fatal(new RowError(
                    1, null, "BAD_HEADER", "CSV header must be project_id,period_index,amount"));
        }
        Map<String, Integer> index = headerIndex(header);
        int dataRows = lines.size() - 1;
        if (dataRows == 0) {
            return ParseResult.fatal(new RowError(null, null, "EMPTY_IMPORT", "CSV has no data rows"));
        }
        if (dataRows > MAX_ROWS) {
            return ParseResult.fatal(
                    new RowError(null, null, "TOO_MANY_ROWS", "CSV exceeds " + MAX_ROWS + " data rows"));
        }
        List<ParsedCashFlow> rows = new ArrayList<>();
        List<RowError> errors = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int i = 1; i < lines.size(); i++) {
            int rowNo = i + 1;
            List<String> fields;
            try {
                fields = split(lines.get(i));
            } catch (IllegalArgumentException ex) {
                errors.add(new RowError(rowNo, null, "BAD_ROW", ex.getMessage()));
                continue;
            }
            if (fields.size() != HEADER.size()) {
                errors.add(new RowError(rowNo, null, "ROW_COLUMN_COUNT", "Expected 3 columns"));
                continue;
            }
            ParsedCashFlow flow = readRow(rowNo, fields, index, errors);
            if (flow == null) {
                continue;
            }
            String key = flow.projectId() + "#" + flow.periodIndex();
            if (!seen.add(key)) {
                errors.add(new RowError(
                        rowNo,
                        "period_index",
                        "DUPLICATE_PERIOD",
                        "Duplicate project and period"));
                continue;
            }
            rows.add(flow);
        }
        return ParseResult.parsed(dataRows, rows, errors);
    }

    private static Map<String, Integer> headerIndex(List<String> header) {
        Map<String, Integer> index = new HashMap<>();
        for (int i = 0; i < header.size(); i++) {
            index.put(header.get(i).toLowerCase(Locale.ROOT), i);
        }
        return index;
    }

    private static ParsedCashFlow readRow(
            int rowNo, List<String> fields, Map<String, Integer> index, List<RowError> errors) {
        String projectRaw = fields.get(index.get("project_id"));
        String periodRaw = fields.get(index.get("period_index"));
        String amountRaw = fields.get(index.get("amount"));
        boolean broken = false;
        UUID projectId = null;
        if (projectRaw.isBlank()) {
            errors.add(new RowError(rowNo, "project_id", "MISSING_VALUE", "project_id is required"));
            broken = true;
        } else {
            try {
                projectId = UUID.fromString(projectRaw);
            } catch (IllegalArgumentException ex) {
                errors.add(new RowError(rowNo, "project_id", "INVALID_PROJECT_ID", "project_id is not a UUID"));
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
        return new ParsedCashFlow(rowNo, projectId, period, amount);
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

    static List<String> split(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        current.append('"');
                        i++;
                    } else {
                        quoted = false;
                    }
                } else {
                    current.append(c);
                }
            } else if (c == '"') {
                quoted = true;
            } else if (c == ',') {
                fields.add(current.toString().strip());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        if (quoted) {
            throw new IllegalArgumentException("Unbalanced quotes");
        }
        fields.add(current.toString().strip());
        return fields;
    }

    private static final class FinanceAmountException extends RuntimeException {
        private final String code;

        private FinanceAmountException(String code, String message) {
            super(message);
            this.code = code;
        }
    }
}
