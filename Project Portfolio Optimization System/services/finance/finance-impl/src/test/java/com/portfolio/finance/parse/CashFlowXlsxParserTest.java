package com.portfolio.finance.parse;

import static org.assertj.core.api.Assertions.assertThat;

import com.portfolio.finance.support.XlsxSheets;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class CashFlowXlsxParserTest {

    private static final String PROJECT = "PRJ-PORTAL";
    private final CashFlowXlsxParser parser = new CashFlowXlsxParser();

    @Test
    void rejectsAValuePastTheHeader() {
        byte[] xlsx = XlsxSheets.sheet(new Object[][] {
            {"amount", "project_code", "period_index"},
            {-100.5d, PROJECT, 0, "extra"}
        });

        ParseResult result = parser.parse(xlsx);

        assertThat(result.fatal()).isNull();
        assertThat(result.dataRowCount()).isEqualTo(1);
        assertThat(result.rows()).isEmpty();
        assertThat(result.errors()).extracting(RowError::code).containsExactly("ROW_COLUMN_COUNT");
        assertThat(result.errors().getFirst().rowNo()).isEqualTo(2);
    }

    @Test
    void parsesNumericAndTextCells() {
        byte[] xlsx = XlsxSheets.firstOfTwo(
                new Object[][] {
                    {"amount", "project_code", "period_index"},
                    {-100.5d, PROJECT, 0},
                    {"110", PROJECT, "1"}
                },
                new Object[][] {{"not", "a", "header"}, {"x", "y", "z"}});

        ParseResult result = parser.parse(xlsx);

        assertThat(result.fatal()).isNull();
        assertThat(result.errors()).isEmpty();
        assertThat(result.dataRowCount()).isEqualTo(2);
        assertThat(result.rows())
                .containsExactly(
                        new ParsedCashFlow(2, PROJECT, 0, new BigDecimal("-100.5000")),
                        new ParsedCashFlow(3, PROJECT, 1, new BigDecimal("110.0000")));
    }

    @Test
    void reportsSheetRowNumbersAndKeepsValidRows() {
        Object[][] rows = new Object[5][];
        rows[1] = new Object[] {"project_code", "period_index", "amount"};
        rows[2] = new Object[] {PROJECT, 0, -100};
        rows[4] = new Object[] {"", 1, "10"};
        ParseResult result = parser.parse(XlsxSheets.sheet(rows));

        assertThat(result.fatal()).isNull();
        assertThat(result.dataRowCount()).isEqualTo(2);
        assertThat(result.rows()).containsExactly(new ParsedCashFlow(3, PROJECT, 0, new BigDecimal("-100.0000")));
        assertThat(result.errors()).containsExactly(new RowError(5, "project_code", "MISSING_VALUE", "project_code is required"));
    }

    @Test
    void reportsDuplicatePeriodAndInvalidPeriod() {
        byte[] xlsx = XlsxSheets.sheet(new Object[][] {
            {"project_code", "period_index", "amount"},
            {PROJECT, 0, -100},
            {PROJECT, 0, 5},
            {PROJECT, -1, 5}
        });

        ParseResult result = parser.parse(xlsx);

        assertThat(result.rows()).containsExactly(new ParsedCashFlow(2, PROJECT, 0, new BigDecimal("-100.0000")));
        assertThat(result.errors()).extracting(RowError::code).containsExactly("DUPLICATE_PERIOD", "INVALID_PERIOD");
        assertThat(result.errors()).extracting(RowError::rowNo).containsExactly(3, 4);
    }

    @Test
    void rejectsMissingHeaderColumns() {
        ParseResult result = parser.parse(XlsxSheets.sheet(new Object[][] {{"project_code", "amount"}}));

        assertThat(result.fatal().code()).isEqualTo("BAD_HEADER");
        assertThat(result.fatal().rowNo()).isEqualTo(1);
        assertThat(result.rows()).isEmpty();
    }

    @Test
    void rejectsEmptyFile() {
        ParseResult result = parser.parse(new byte[0]);

        assertThat(result.fatal().code()).isEqualTo("EMPTY_IMPORT");
    }

    @Test
    void rejectsUnreadableBytes() {
        ParseResult result = parser.parse(new byte[] {1, 2, 3, 4});

        assertThat(result.fatal().code()).isEqualTo("BAD_FILE");
    }
}
