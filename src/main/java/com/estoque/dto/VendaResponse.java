package com.estoque.dto;

import com.estoque.model.FormaPagamento;
import com.estoque.model.ItemVenda;
import com.estoque.model.Pagamento;
import com.estoque.model.StatusVenda;
import com.estoque.model.UnidadeMedida;
import com.estoque.model.Venda;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Venda como foi gravada: serve também para imprimir o comprovante não fiscal. */
public record VendaResponse(
        Long id,
        Long numero,
        Long caixaId,
        String operador,
        StatusVenda status,
        LocalDateTime dataHora,
        BigDecimal subtotal,
        BigDecimal descontoItens,
        BigDecimal descontoVenda,
        BigDecimal total,
        BigDecimal troco,
        List<Item> itens,
        List<PagamentoFeito> pagamentos) {

    public record Item(Long produtoId, String sku, String nome, UnidadeMedida unidade, BigDecimal quantidade,
                       BigDecimal precoTabela, BigDecimal precoUnitario, BigDecimal subtotal, BigDecimal desconto,
                       BigDecimal total) {
        static Item from(ItemVenda i) {
            return new Item(i.getProduto().getId(), i.getSku(), i.getNome(), i.getUnidade(), i.getQuantidade(),
                    i.getPrecoTabela(), i.getPrecoUnitario(), i.getSubtotal(), i.getDesconto(), i.getTotal());
        }
    }

    /** valor = parte aplicada à venda; valorRecebido - valor = troco (só no dinheiro). */
    public record PagamentoFeito(FormaPagamento forma, BigDecimal valor, BigDecimal valorRecebido) {
        static PagamentoFeito from(Pagamento p) {
            return new PagamentoFeito(p.getForma(), p.getValor(), p.getValorRecebido());
        }
    }

    public static VendaResponse from(Venda v) {
        return new VendaResponse(v.getId(), v.getNumero(), v.getCaixa().getId(), v.getOperador().getLogin(),
                v.getStatus(), v.getDataHora(), v.getSubtotal(), v.getDescontoItens(), v.getDescontoVenda(),
                v.getTotal(), v.getTroco(),
                v.getItens().stream().map(Item::from).toList(),
                v.getPagamentos().stream().map(PagamentoFeito::from).toList());
    }
}
