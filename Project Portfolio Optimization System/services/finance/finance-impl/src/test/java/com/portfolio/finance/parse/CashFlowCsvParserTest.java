package com.portfolio.finance.parse;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CashFlowCsvParserTest {

    private static final UUID PROJECT = UUID.fromString("00000000-0000-4000-8000-000000000701");
    private final CashFlowCsvParser parser = new CashFlowCsvParser();

    @Test
    void parsesHeaderInAnyOrderAndStripsBom() {
        String csv = "\uFEFFamount,project_id,period_index\n-100.5," + PROJECT + ",0\n";
        ParseResult result = parser.parse(csv.getBytes(StandardCharsets.UTF_8));

        assertThat(result.fatal()).isNull();
        assertThat(result.errors()).isEmpty();
        assertThat(result.dataRowCount()).isEqualTo(1);
        assertThat(result.rows()).containsExactly(new ParsedCashFlow(2, PROJECT, 0, new BigDecimal("-100.5000")));
    }

    @Test
    void reportsRowErrorsAndKeepsValidRows() {
        String csv = """
                project_id,period_index,amount
                %s,0,-100
                not-a-uuid,1,10
                %s,0,5
                %s,-1,5
                """.formatted(PROJECT, PROJECT, PROJECT);
        ParseResult result = parser.parse(csv.getBytes(StandardCharsets.UTF_8));

        assertThat(result.fatal()).isNull();
        assertThat(result.dataRowCount()).isEqualTo(4);
        assertThat(result.rows()).containsExactly(new ParsedCashFlow(2, PROJECT, 0, new BigDecimal("-100.0000")));
        assertThat(result.errors()).extracting(RowError::code)
                .containsExactly("INVALID_PROJECT_ID", "DUPLICATE_PERIOD", "INVALID_PERIOD");
    }

    @Test
    void rejectsMissingHeaderColumns() {
        ParseResult result = parser.parse("project_id,amount\n".getBytes(StandardCharsets.UTF_8));

        assertThat(result.fatal().code()).isEqualTo("BAD_HEADER");
        assertThat(result.rows()).isEmpty();
    }

    @Test
    void rejectsEmptyFile() {
        ParseResult result = parser.parse(new byte[0]);

        assertThat(result.fatal().code()).isEqualTo("EMPTY_IMPORT");
    }
}
