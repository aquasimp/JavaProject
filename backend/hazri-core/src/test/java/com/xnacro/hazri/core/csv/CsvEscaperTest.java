package com.xnacro.hazri.core.csv;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CsvEscaperTest {

    @Test
    void escapesQuotesCommasAndFormulaTriggers() {
        assertThat(CsvEscaper.escapeCell("=CMD|'/C calc'!A0")).isEqualTo("'=CMD|'/C calc'!A0");
        assertThat(CsvEscaper.escapeCell("+1+1")).isEqualTo("'+1+1");
        assertThat(CsvEscaper.escapeCell("-2+3")).isEqualTo("'-2+3");
        assertThat(CsvEscaper.escapeCell("@SUM(A1:A2)")).isEqualTo("'@SUM(A1:A2)");
        assertThat(CsvEscaper.escapeCell(" =1+1")).isEqualTo("' =1+1");
        assertThat(CsvEscaper.escapeCell("Kumar, \"Prince\""))
                .isEqualTo("\"Kumar, \"\"Prince\"\"\"");
        assertThat(CsvEscaper.toCsvRow("24CS001", "Prince Kumar", "PRESENT"))
                .isEqualTo("24CS001,Prince Kumar,PRESENT");
    }
}
