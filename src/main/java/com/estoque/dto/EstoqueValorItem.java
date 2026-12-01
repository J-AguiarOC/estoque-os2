package com.estoque.dto;

import com.estoque.model.Produto;

import java.math.BigDecimal;

public record EstoqueValorItem(
        Long produtoId,
        String sku,
        String nome,
        int quantidade,
        @Custo BigDecimal precoCusto,
        BigDecimal precoVenda,
        @Custo BigDecimal valorCusto,
        BigDecimal valorVenda) {

    public static EstoqueValorItem from(Produto p) {
        BigDecimal qtd = BigDecimal.valueOf(p.getQuantidadeEstoque());
        return new EstoqueValorItem(p.getId(), p.getSku(), p.getNome(), p.getQuantidadeEstoque(),
                p.getPrecoCusto(), p.getPrecoVenda(),
                p.getPrecoCusto().multiply(qtd), p.getPrecoVenda().multiply(qtd));
    }
}
