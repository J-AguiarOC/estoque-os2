package com.estoque.util;

import com.estoque.model.UnidadeMedida;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.NumberFormat;
import java.util.Locale;

/**
 * Números em texto para pessoas (mensagens de erro, comprovantes, detalhes da auditoria), em pt-BR.
 * Valores que outro programa lê (CSV, campos da auditoria) não passam por aqui. Os formatadores do
 * {@code java.text} não são thread-safe: cada chamada cria o seu.
 */
public final class Formato {

    private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");

    private Formato() {
    }

    /** {@code R$ 1.234,56}, com espaço comum depois do símbolo (o Java usa o não separável). */
    public static String reais(BigDecimal valor) {
        return NumberFormat.getCurrencyInstance(PT_BR).format(valor).replace(' ', ' ');
    }

    /** {@code 500 UN}, {@code 1,25 KG}: sem zeros à direita, com milhar. */
    public static String quantidade(BigDecimal valor, UnidadeMedida unidade) {
        return decimal(valor) + " " + unidade.name();
    }

    /** {@code 12,5%}. */
    public static String percentual(BigDecimal valor) {
        return decimal(valor) + "%";
    }

    private static String decimal(BigDecimal valor) {
        return new DecimalFormat("#,##0.###", DecimalFormatSymbols.getInstance(PT_BR)).format(valor);
    }
}
