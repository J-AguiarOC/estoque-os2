package com.estoque.util;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Gerador de CSV mínimo, pensado para abrir direto no Excel pt-BR:
 * separador ';', decimal ',', UTF-8 com BOM. Protege contra "CSV injection".
 */
public final class Csv {

    private static final char SEPARADOR = ';';

    private Csv() {
    }

    public static byte[] gerar(List<String> cabecalho, List<? extends List<?>> linhas) {
        StringBuilder sb = new StringBuilder("\uFEFF");
        escreverLinha(sb, cabecalho);
        for (List<?> linha : linhas) {
            escreverLinha(sb, linha);
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static void escreverLinha(StringBuilder sb, List<?> celulas) {
        for (int i = 0; i < celulas.size(); i++) {
            if (i > 0) {
                sb.append(SEPARADOR);
            }
            sb.append(celula(celulas.get(i)));
        }
        sb.append("\r\n");
    }

    private static String celula(Object valor) {
        if (valor == null) {
            return "";
        }
        if (valor instanceof BigDecimal numero) {
            return numero.toPlainString().replace('.', ',');
        }
        String texto = valor.toString();
        // texto começando com = + - @ pode ser interpretado como fórmula pelo Excel
        if (!(valor instanceof Number) && !texto.isEmpty() && "=+-@\t\r".indexOf(texto.charAt(0)) >= 0) {
            texto = "'" + texto;
        }
        if (texto.indexOf(SEPARADOR) >= 0 || texto.indexOf('"') >= 0
                || texto.indexOf('\n') >= 0 || texto.indexOf('\r') >= 0) {
            texto = '"' + texto.replace("\"", "\"\"") + '"';
        }
        return texto;
    }
}
