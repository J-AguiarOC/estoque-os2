package com.estoque.dto;

import com.estoque.model.Produto;
import com.estoque.model.UnidadeMedida;
import com.estoque.util.Dinheiro;

import java.math.BigDecimal;

public record EstoqueValorItem(
        Long produtoId,
        String sku,
        String nome,
        UnidadeMedida unidade,
        BigDecimal quantidade,
        @Custo BigDecimal precoCusto,
        BigDecimal precoVenda,
        @Custo BigDecimal valorCusto,
        BigDecimal valorVenda) {

    public static EstoqueValorItem from(Produto p) {
        BigDecimal qtd = p.getQuantidadeEstoque();
        return new EstoqueValorItem(p.getId(), p.getSku(), p.getNome(), p.getUnidade(), qtd,
                p.getPrecoCusto(), p.getPrecoVenda(),
                Dinheiro.de(p.getPrecoCusto().multiply(qtd)), Dinheiro.de(p.getPrecoVenda().multiply(qtd)));
    }
}
