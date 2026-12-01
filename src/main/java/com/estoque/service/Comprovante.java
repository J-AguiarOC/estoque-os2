package com.estoque.service;

import com.estoque.dto.VendaResponse;
import com.estoque.model.StatusVenda;
import com.estoque.util.Quantidade;
import org.springframework.web.util.HtmlUtils;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Comprovante NÃO fiscal em cupom de 80 mm (escopo 4.8), impresso pelo navegador (window.print).
 * Função pura sobre o DTO da venda: todo texto que veio do cadastro passa por escape de HTML.
 */
public final class Comprovante {

    public static final String SEM_VALOR_FISCAL = "Este comprovante não possui valor fiscal.";

    private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private static final String ESTILO = """
            @page { size: 80mm auto; margin: 0; }
            body { width: 72mm; margin: 4mm; font: 12px/1.35 monospace; color: #000; background: #fff; }
            h1 { font-size: 14px; text-align: center; margin: 0 0 4px; }
            .centro { text-align: center; }
            .linha { display: flex; justify-content: space-between; gap: 8px; }
            .item { margin-top: 4px; }
            .det { padding-left: 8px; }
            .total { font-weight: bold; font-size: 14px; }
            .aviso { margin-top: 8px; text-align: center; font-weight: bold; }
            hr { border: 0; border-top: 1px dashed #000; margin: 6px 0; }
            """;

    private Comprovante() {
    }

    public static String html(VendaResponse v) {
        StringBuilder b = new StringBuilder(2048);
        b.append("<!doctype html><html lang=\"pt-BR\"><head><meta charset=\"utf-8\">")
                .append("<title>Venda ").append(v.numero()).append("</title><style>").append(ESTILO)
                .append("</style></head><body>");
        b.append("<h1>COMPROVANTE DE VENDA</h1>");
        b.append("<div class=\"centro\">NÃO FISCAL</div><hr>");
        b.append("<div class=\"linha\"><span>Venda nº ").append(v.numero()).append("</span><span>")
                .append(v.dataHora().format(DATA_HORA)).append("</span></div>");
        b.append("<div>Operador: ").append(e(v.operador())).append("</div>");
        if (v.status() == StatusVenda.CANCELADA) {
            b.append("<div class=\"aviso\">VENDA CANCELADA</div>");
        }
        b.append("<hr>");

        for (VendaResponse.Item i : v.itens()) {
            b.append("<div class=\"item\">").append(e(i.sku())).append(" ").append(e(i.nome())).append("</div>");
            b.append("<div class=\"linha det\"><span>")
                    .append(e(Quantidade.formatar(i.quantidade(), i.unidade()))).append(" x ")
                    .append(r(i.precoUnitario())).append("</span><span>").append(r(i.subtotal())).append("</span></div>");
            if (i.desconto().signum() > 0) {
                linha(b, "det", "Desconto", "-" + r(i.desconto()));
            }
        }
        b.append("<hr>");
        linha(b, null, "Subtotal", r(v.subtotal()));
        if (v.descontoItens().signum() > 0) {
            linha(b, null, "Descontos nos itens", "-" + r(v.descontoItens()));
        }
        if (v.descontoVenda().signum() > 0) {
            linha(b, null, "Desconto na venda", "-" + r(v.descontoVenda()));
        }
        linha(b, "total", "TOTAL", r(v.total()));
        b.append("<hr>");
        for (VendaResponse.PagamentoFeito p : v.pagamentos()) {
            linha(b, null, nomeForma(p.forma().name()), r(p.valorRecebido()));
        }
        if (v.troco().signum() > 0) {
            linha(b, null, "Troco", r(v.troco()));
        }
        if (v.valorDevolvido().signum() > 0) {
            b.append("<hr>");
            linha(b, null, "Devolvido ao cliente", r(v.valorDevolvido()));
        }
        b.append("<hr><div class=\"aviso\">").append(e(SEM_VALOR_FISCAL)).append("</div>");
        b.append("</body></html>");
        return b.toString();
    }

    private static void linha(StringBuilder b, String classe, String rotulo, String valor) {
        b.append("<div class=\"linha").append(classe == null ? "" : " " + classe).append("\"><span>")
                .append(e(rotulo)).append("</span><span>").append(e(valor)).append("</span></div>");
    }

    private static String nomeForma(String forma) {
        return switch (forma) {
            case "DINHEIRO" -> "Dinheiro";
            case "PIX" -> "Pix";
            case "DEBITO" -> "Cartão de débito";
            case "CREDITO" -> "Cartão de crédito";
            default -> forma;
        };
    }

    /** R$ no formato brasileiro (1.234,56). */
    static String r(BigDecimal valor) {
        return NumberFormat.getCurrencyInstance(PT_BR).format(valor).replace(' ', ' ');
    }

    private static String e(String texto) {
        return HtmlUtils.htmlEscape(texto == null ? "" : texto, "UTF-8");
    }
}
