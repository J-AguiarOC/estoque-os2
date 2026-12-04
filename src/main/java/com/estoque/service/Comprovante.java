package com.estoque.service;

import com.estoque.dto.VendaResponse;
import com.estoque.model.FormaPagamento;
import com.estoque.model.StatusVenda;
import com.estoque.util.Quantidade;

import java.time.format.DateTimeFormatter;

import static com.estoque.service.Cupom.reais;

/**
 * Comprovante NÃO fiscal em cupom de 80 mm (escopo 4.8), impresso pelo navegador (window.print).
 * Função pura sobre o DTO da venda; o escape de HTML e a altura da página ficam no {@link Cupom}.
 */
public final class Comprovante {

    /** Frase do rodapé, além do "SEM VALOR FISCAL" em destaque. */
    public static final String NAO_SUBSTITUI_NOTA = "Este comprovante não possui valor fiscal e não substitui a nota fiscal.";

    static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private Comprovante() {
    }

    public static String html(VendaResponse v) {
        Cupom c = new Cupom()
                .titulo("COMPROVANTE DE VENDA")
                .centro(Cupom.SEM_VALOR_FISCAL)
                .separador()
                .linha("Venda nº " + v.numero(), v.dataHora().format(DATA_HORA))
                .texto("Operador: " + v.operador());
        if (v.clienteNome() != null) {
            c.texto("Cliente: " + v.clienteNome());
        }
        if (v.status() == StatusVenda.CANCELADA) {
            c.aviso("VENDA CANCELADA");
        }
        c.separador();

        for (VendaResponse.Item i : v.itens()) {
            c.item(i.sku() + " " + i.nome())
                    .detalhe(Quantidade.formatar(i.quantidade(), i.unidade()) + " x " + reais(i.precoUnitario()),
                            reais(i.subtotal()));
            if (i.desconto().signum() > 0) {
                c.detalhe("Desconto", "-" + reais(i.desconto()));
            }
        }
        c.separador().linha("Subtotal", reais(v.subtotal()));
        if (v.descontoItens().signum() > 0) {
            c.linha("Descontos nos itens", "-" + reais(v.descontoItens()));
        }
        if (v.descontoVenda().signum() > 0) {
            c.linha("Desconto na venda", "-" + reais(v.descontoVenda()));
        }
        c.total("TOTAL", reais(v.total())).separador();
        for (VendaResponse.PagamentoFeito p : v.pagamentos()) {
            c.linha(nomeForma(p.forma()), reais(p.valorRecebido()));
        }
        if (v.troco().signum() > 0) {
            c.linha("Troco", reais(v.troco()));
        }
        if (v.valorDevolvido().signum() > 0) {
            c.separador().linha("Devolvido ao cliente", reais(v.valorDevolvido()));
        }
        c.separador().aviso(Cupom.SEM_VALOR_FISCAL).centro(NAO_SUBSTITUI_NOTA);
        return c.html("Venda " + v.numero());
    }

    static String nomeForma(FormaPagamento forma) {
        return switch (forma) {
            case DINHEIRO -> "Dinheiro";
            case PIX -> "Pix";
            case DEBITO -> "Cartão de débito";
            case CREDITO -> "Cartão de crédito";
        };
    }
}
