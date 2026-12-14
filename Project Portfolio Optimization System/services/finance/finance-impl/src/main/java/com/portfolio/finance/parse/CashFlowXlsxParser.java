package com.portfolio.finance.parse;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFCell;
import org.springframework.stereotype.Component;

@Component
public class CashFlowXlsxParser {

    public ParseResult parse(byte[] content) {
        if (content == null || content.length == 0) {
            return ParseResult.fatal(new RowError(null, null, "EMPTY_IMPORT", "XLSX is empty"));
        }
        try (InputStream in = new ByteArrayInputStream(content);
                Workbook workbook = WorkbookFactory.create(in)) {
            if (workbook.getNumberOfSheets() == 0) {
                return ParseResult.fatal(new RowError(null, null, "EMPTY_IMPORT", "XLSX is empty"));
            }
            return parseSheet(workbook.getSheetAt(0));
        } catch (IOException | RuntimeException ex) {
            return ParseResult.fatal(new RowError(null, null, "BAD_FILE", "XLSX could not be read"));
        }
    }

    private static ParseResult parseSheet(Sheet sheet) {
        Row headerRow = null;
        for (Row row : sheet) {
            if (!isBlank(row)) {
                headerRow = row;
                break;
            }
        }
        if (headerRow == null) {
            return ParseResult.fatal(new RowError(null, null, "EMPTY_IMPORT", "XLSX is empty"));
        }
        int width = headerRow.getLastCellNum();
        List<String> header = new ArrayList<>();
        for (int c = 0; c < width; c++) {
            header.add(cellText(headerRow.getCell(c)));
        }
        List<CashFlowRows.DataRow> data = new ArrayList<>();
        boolean seenHeader = false;
        for (Row row : sheet) {
            if (!seenHeader) {
                if (row.getRowNum() == headerRow.getRowNum()) {
                    seenHeader = true;
                }
                continue;
            }
            if (isBlank(row)) {
                continue;
            }
            List<String> cells = new ArrayList<>();
            for (int c = 0; c < header.size(); c++) {
                cells.add(cellText(row.getCell(c)));
            }
            boolean extra = false;
            int last = row.getLastCellNum();
            for (int c = header.size(); c < last; c++) {
                if (!cellText(row.getCell(c)).isBlank()) {
                    extra = true;
                    break;
                }
            }
            if (extra) {
                cells.add("");
            }
            data.add(new CashFlowRows.DataRow(row.getRowNum() + 1, cells));
        }
        return CashFlowRows.parse(
                headerRow.getRowNum() + 1,
                header,
                data,
                "XLSX has no data rows",
                "XLSX header must be project_code,period_index,amount",
                "XLSX exceeds " + CashFlowRows.MAX_ROWS + " data rows");
    }

    private static boolean isBlank(Row row) {
        if (row == null) {
            return true;
        }
        for (Cell cell : row) {
            if (!cellText(cell).isBlank()) {
                return false;
            }
        }
        return true;
    }

    private static String cellText(Cell cell) {
        if (cell == null) {
            return "";
        }
        CellType type = cell.getCellType();
        if (type == CellType.FORMULA) {
            type = cell.getCachedFormulaResultType();
        }
        if (type == CellType.STRING) {
            String text = cell.getStringCellValue();
            return text == null ? "" : text.strip();
        }
        if (type == CellType.NUMERIC) {
            if (cell instanceof XSSFCell xssf) {
                String raw = xssf.getRawValue();
                if (raw != null && !raw.isBlank()) {
                    try {
                        return new BigDecimal(raw).stripTrailingZeros().toPlainString();
                    } catch (NumberFormatException ex) {
                        return raw.strip();
                    }
                }
            }
            return BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros().toPlainString();
        }
        if (type == CellType.BOOLEAN) {
            return Boolean.toString(cell.getBooleanCellValue());
        }
        return "";
    }
}
