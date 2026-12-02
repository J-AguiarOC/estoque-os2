package com.estoque.service;

import org.springframework.web.util.HtmlUtils;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;

/**
 * Monta um cupom de 80 mm em HTML para a impressão do navegador (comprovante de venda e de fechamento de caixa).
 * Todo texto passa por escape de HTML. Não há script: o HTML vai com CSP {@code default-src 'none'}.
 * <p>
 * <b>Altura da página.</b> O Chrome ignora {@code @page { size: 80mm auto }} (CSS inválido: o tamanho é uma ou
 * duas medidas) e imprime em Carta ou A4. Por isso a altura é estimada aqui, linha a linha, e vai no
 * {@code @page}: o cupom sai numa página só, com pouca sobra de papel no fim. A estimativa é folgada (conta
 * 37 colunas, quando a fonte monoespaçada do navegador cabe de 37 a 41 em 72 mm).
 */
public final class Cupom {

    /** Frase obrigatória do comprovante não fiscal (escopo 4.8). */
    public static final String SEM_VALOR_FISCAL = "SEM VALOR FISCAL";

    /** Caracteres de 12px monoespaçados que cabem, com folga, numa linha de 72 mm. */
    static final int COLUNAS = 37;

    private static final double LINHA_PX = 12 * 1.35;
    private static final double LINHA_GRANDE_PX = 14 * 1.35;
    private static final double SEPARADOR_PX = 13;
    private static final double MM_POR_PX = 25.4 / 96;
    private static final int MARGENS_MM = 8;
    private static final int FOLGA_MM = 8;

    private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");

    private static final String ESTILO = """
            body { width: 72mm; margin: 4mm; font: 12px/1.35 monospace; color: #000; background: #fff; }
            h1 { font-size: 14px; line-height: 1.35; text-align: center; margin: 0 0 4px; }
            .centro { text-align: center; }
            .linha { display: flex; justify-content: space-between; gap: 8px; }
            .linha span:last-child { white-space: nowrap; }
            .item { margin-top: 4px; }
            .det { padding-left: 8px; }
            .total { font-weight: bold; font-size: 14px; }
            .aviso { margin-top: 8px; text-align: center; font-weight: bold; }
            .assinatura { margin-top: 28px; border-top: 1px solid #000; text-align: center; }
            hr { border: 0; border-top: 1px dashed #000; margin: 6px 0; }
            """;

    private final StringBuilder corpo = new StringBuilder(2048);
    private double alturaPx;

    public Cupom titulo(String texto) {
        corpo.append("<h1>").append(e(texto)).append("</h1>");
        alturaPx += linhas(texto, COLUNAS - 5) * LINHA_GRANDE_PX + 4;
        return this;
    }

    public Cupom centro(String texto) {
        return bloco("centro", texto, 0);
    }

    public Cupom texto(String texto) {
        return bloco(null, texto, 0);
    }

    /** Começo de um item (nome do produto), com um respiro acima. */
    public Cupom item(String texto) {
        return bloco("item", texto, 4);
    }

    /** Texto em negrito e centralizado, com respiro acima ("VENDA CANCELADA", "SEM VALOR FISCAL"). */
    public Cupom aviso(String texto) {
        return bloco("aviso", texto, 8);
    }

    /** Rótulo à esquerda, valor à direita. */
    public Cupom linha(String rotulo, String valor) {
        return linha("linha", rotulo, valor, LINHA_PX);
    }

    /** Linha recuada, abaixo de um item. */
    public Cupom detalhe(String rotulo, String valor) {
        return linha("linha det", rotulo, valor, LINHA_PX);
    }

    public Cupom total(String rotulo, String valor) {
        return linha("linha total", rotulo, valor, LINHA_GRANDE_PX);
    }

    public Cupom separador() {
        corpo.append("<hr>");
        alturaPx += SEPARADOR_PX;
        return this;
    }

    /** Linha para assinatura, com o nome embaixo. */
    public Cupom assinatura(String rotulo) {
        corpo.append("<div class=\"assinatura\">").append(e(rotulo)).append("</div>");
        alturaPx += 28 + 1 + linhas(rotulo, COLUNAS) * LINHA_PX;
        return this;
    }

    /** Altura estimada da página, em mm: conteúdo + margens + folga. */
    public int alturaMm() {
        return (int) Math.ceil(alturaPx * MM_POR_PX) + MARGENS_MM + FOLGA_MM;
    }

    public String html(String tituloDocumento) {
        return "<!doctype html><html lang=\"pt-BR\"><head><meta charset=\"utf-8\"><title>" + e(tituloDocumento)
                + "</title><style>@page { size: 80mm " + alturaMm() + "mm; margin: 0; }\n" + ESTILO
                + "</style></head><body>" + corpo + "</body></html>";
    }

    /** R$ no formato brasileiro (R$ 1.234,56), com espaço comum depois do símbolo. */
    public static String reais(BigDecimal valor) {
        return NumberFormat.getCurrencyInstance(PT_BR).format(valor).replace(' ', ' ');
    }

    private Cupom bloco(String classe, String texto, double respiroPx) {
        corpo.append(classe == null ? "<div>" : "<div class=\"" + classe + "\">").append(e(texto)).append("</div>");
        alturaPx += respiroPx + linhas(texto, COLUNAS) * LINHA_PX;
        return this;
    }

    private Cupom linha(String classe, String rotulo, String valor, double alturaLinha) {
        corpo.append("<div class=\"").append(classe).append("\"><span>").append(e(rotulo)).append("</span><span>")
                .append(e(valor)).append("</span></div>");
        // o valor não quebra; o rótulo quebra no espaço que sobra
        int espaco = Math.max(10, COLUNAS - tamanho(valor) - 1);
        alturaPx += linhas(rotulo, espaco) * alturaLinha;
        return this;
    }

    static int linhas(String texto, int colunas) {
        return Math.max(1, (tamanho(texto) + colunas - 1) / colunas);
    }

    private static int tamanho(String texto) {
        return texto == null ? 0 : texto.length();
    }

    private static String e(String texto) {
        return HtmlUtils.htmlEscape(texto == null ? "" : texto, "UTF-8");
    }
}
