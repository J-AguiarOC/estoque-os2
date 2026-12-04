package com.estoque.dto;

import com.estoque.model.Devolucao;
import com.estoque.model.FormaPagamento;
import com.estoque.model.ItemDevolucao;
import com.estoque.model.ItemVenda;
import com.estoque.model.Pagamento;
import com.estoque.model.Reembolso;
import com.estoque.model.StatusVenda;
import com.estoque.model.TipoDevolucao;
import com.estoque.model.UnidadeMedida;
import com.estoque.model.Venda;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Venda como foi gravada, com o que já foi devolvido: serve também para o comprovante não fiscal. */
public record VendaResponse(
        Long id,
        Long numero,
        Long caixaId,
        String operador,
        Long clienteId,
        String clienteNome,
        StatusVenda status,
        LocalDateTime dataHora,
        BigDecimal subtotal,
        BigDecimal descontoItens,
        BigDecimal descontoVenda,
        BigDecimal total,
        BigDecimal troco,
        BigDecimal valorDevolvido,
        List<Item> itens,
        List<PagamentoFeito> pagamentos,
        List<DevolucaoFeita> devolucoes) {

    public record Item(Long produtoId, String sku, String nome, UnidadeMedida unidade, BigDecimal quantidade,
                       BigDecimal precoTabela, BigDecimal precoUnitario, BigDecimal subtotal, BigDecimal desconto,
                       BigDecimal total, BigDecimal quantidadeDevolvida, BigDecimal valorDevolvido) {
        static Item from(ItemVenda i) {
            return new Item(i.getProduto().getId(), i.getSku(), i.getNome(), i.getUnidade(), i.getQuantidade(),
                    i.getPrecoTabela(), i.getPrecoUnitario(), i.getSubtotal(), i.getDesconto(), i.getTotal(),
                    i.getQuantidadeDevolvida(), i.getValorDevolvido());
        }
    }

    /** valor = parte aplicada à venda; valorRecebido - valor = troco (só no dinheiro). */
    public record PagamentoFeito(FormaPagamento forma, BigDecimal valor, BigDecimal valorRecebido) {
        static PagamentoFeito from(Pagamento p) {
            return new PagamentoFeito(p.getForma(), p.getValor(), p.getValorRecebido());
        }
    }

    /** Cancelamento ou devolução: o que voltou ao estoque e como o dinheiro voltou ao cliente. */
    public record DevolucaoFeita(Long id, TipoDevolucao tipo, String motivo, String usuario, LocalDateTime dataHora,
                                 BigDecimal valor, Long caixaId, List<ItemDevolvido> itens,
                                 List<ReembolsoFeito> reembolsos) {
        static DevolucaoFeita from(Devolucao d) {
            return new DevolucaoFeita(d.getId(), d.getTipo(), d.getMotivo(), d.getUsuarioLogin(), d.getDataHora(),
                    d.getValor(), d.getCaixa().getId(),
                    d.getItens().stream().map(ItemDevolvido::from).toList(),
                    d.getReembolsos().stream().map(ReembolsoFeito::from).toList());
        }
    }

    public record ItemDevolvido(Long produtoId, String sku, BigDecimal quantidade, BigDecimal valor) {
        static ItemDevolvido from(ItemDevolucao i) {
            return new ItemDevolvido(i.getItemVenda().getProduto().getId(), i.getItemVenda().getSku(),
                    i.getQuantidade(), i.getValor());
        }
    }

    public record ReembolsoFeito(FormaPagamento forma, BigDecimal valor) {
        static ReembolsoFeito from(Reembolso r) {
            return new ReembolsoFeito(r.getForma(), r.getValor());
        }
    }

    public static VendaResponse from(Venda v) {
        return new VendaResponse(v.getId(), v.getNumero(), v.getCaixa().getId(), v.getOperador().getLogin(),
                v.getClienteId(), v.getClienteNome(), v.getStatus(), v.getDataHora(), v.getSubtotal(), v.getDescontoItens(), v.getDescontoVenda(),
                v.getTotal(), v.getTroco(), v.getValorDevolvido(),
                v.getItens().stream().map(Item::from).toList(),
                v.getPagamentos().stream().map(PagamentoFeito::from).toList(),
                v.getDevolucoes().stream().map(DevolucaoFeita::from).toList());
    }
}
