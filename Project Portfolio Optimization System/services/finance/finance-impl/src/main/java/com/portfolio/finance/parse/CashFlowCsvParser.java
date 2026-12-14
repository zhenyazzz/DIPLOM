package com.portfolio.finance.parse;

import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class CashFlowCsvParser {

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
        List<CashFlowRows.DataRow> data = new ArrayList<>();
        for (int i = 1; i < lines.size(); i++) {
            int rowNo = i + 1;
            try {
                data.add(new CashFlowRows.DataRow(rowNo, split(lines.get(i))));
            } catch (IllegalArgumentException ex) {
                data.add(new CashFlowRows.DataRow(rowNo, List.of(), ex.getMessage()));
            }
        }
        return CashFlowRows.parse(
                1,
                header,
                data,
                "CSV has no data rows",
                "CSV header must be project_code,period_index,amount",
                "CSV exceeds " + CashFlowRows.MAX_ROWS + " data rows");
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
}
