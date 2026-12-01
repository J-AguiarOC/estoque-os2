package com.estoque.dto;

import com.estoque.model.Produto;

import java.math.BigDecimal;

public record ProdutoResponse(
        Long id,
        String sku,
        String nome,
        String descricao,
        @Custo BigDecimal precoCusto,
        BigDecimal precoVenda,
        int quantidadeEstoque,
        int estoqueMinimo,
        boolean abaixoDoMinimo,
        boolean ativo) {

    public static ProdutoResponse from(Produto p) {
        return new ProdutoResponse(p.getId(), p.getSku(), p.getNome(), p.getDescricao(),
                p.getPrecoCusto(), p.getPrecoVenda(), p.getQuantidadeEstoque(),
                p.getEstoqueMinimo(), p.abaixoDoMinimo(), p.isAtivo());
    }
}
