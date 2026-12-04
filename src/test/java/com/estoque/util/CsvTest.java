package com.estoque.util;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** CSV para o Excel pt-BR: separador, decimal, aspas e proteção contra fórmula (AUDITORIA #61). */
class CsvTest {

    /** Corpo do CSV (sem o BOM e sem o cabeçalho "A"). */
    private static String linha(Object... celulas) {
        String csv = new String(Csv.gerar(List.of("A"), List.of(Arrays.asList(celulas))), StandardCharsets.UTF_8);
        assertThat(csv).startsWith("﻿A\r\n");
        return csv.substring("﻿A\r\n".length());
    }

    @Test
    void textoQueOExcelLeriaComoFormulaGanhaApostrofo() {
        assertThat(linha("=HYPERLINK(\"http://x\")")).isEqualTo("\"'=HYPERLINK(\"\"http://x\"\")\"\r\n");
        assertThat(linha("+1")).isEqualTo("'+1\r\n");
        assertThat(linha("-1")).isEqualTo("'-1\r\n");
        assertThat(linha("@SUM(A1)")).isEqualTo("'@SUM(A1)\r\n");
        assertThat(linha("\tx")).isEqualTo("'\tx\r\n");
        assertThat(linha("\rx")).isEqualTo("\"'\rx\"\r\n");
    }

    @Test
    void numeroNegativoNaoEhFormula() {
        assertThat(linha(new BigDecimal("-5.00"), -3)).isEqualTo("-5,00;-3\r\n");
    }

    @Test
    void separadorAspasEQuebraDeLinhaVaoEntreAspas() {
        assertThat(linha("a;b", "diz \"oi\"", "l1\nl2", null, "simples"))
                .isEqualTo("\"a;b\";\"diz \"\"oi\"\"\";\"l1\nl2\";;simples\r\n");
    }
}
