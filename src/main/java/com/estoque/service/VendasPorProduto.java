package com.estoque.service;

import com.estoque.util.Dinheiro;
import com.estoque.util.Quantidade;
import com.estoque.util.Rateio;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Soma o vendido por produto com o desconto da venda rateado entre os itens, pela mesma conta da
 * devolução ({@link Rateio}). Assim a soma dos produtos dá exatamente o total das vendas. Java puro.
 */
final class VendasPorProduto {

    /** Um item vendido; a lista vem na ordem das vendas e, dentro delas, dos itens (por id). */
    record ItemVendido(long vendaId, BigDecimal descontoVenda, long produtoId, BigDecimal quantidade,
                       BigDecimal total) {
    }

    record Soma(BigDecimal quantidade, BigDecimal valor) {
        static final Soma ZERO = new Soma(Quantidade.ZERO, Dinheiro.ZERO);

        Soma mais(BigDecimal q, BigDecimal v) {
            return new Soma(quantidade.add(q), valor.add(v));
        }
    }

    private VendasPorProduto() {
    }

    static Map<Long, Soma> somar(List<ItemVendido> itens) {
        Map<Long, Soma> porProduto = new LinkedHashMap<>();
        int i = 0;
        while (i < itens.size()) {
            long venda = itens.get(i).vendaId();
            List<ItemVendido> daVenda = new ArrayList<>();
            while (i < itens.size() && itens.get(i).vendaId() == venda) {
                daVenda.add(itens.get(i++));
            }
            BigDecimal desconto = Objects.requireNonNullElse(daVenda.getFirst().descontoVenda(), Dinheiro.ZERO);
            List<BigDecimal> partes = Rateio.proporcional(desconto, daVenda.stream().map(ItemVendido::total).toList());
            for (int k = 0; k < daVenda.size(); k++) {
                ItemVendido item = daVenda.get(k);
                porProduto.merge(item.produtoId(), Soma.ZERO.mais(item.quantidade(), item.total().subtract(partes.get(k))),
                        (a, b) -> a.mais(b.quantidade(), b.valor()));
            }
        }
        return porProduto;
    }
}
