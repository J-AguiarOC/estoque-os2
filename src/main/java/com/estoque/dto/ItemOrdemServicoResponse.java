package com.estoque.dto;

import com.estoque.model.ItemOrdemServico;

import java.math.BigDecimal;

public record ItemOrdemServicoResponse(
        Long produtoId,
        String sku,
        String produto,
        int quantidade,
        BigDecimal precoUnitario,
        BigDecimal subtotal) {

    public static ItemOrdemServicoResponse from(ItemOrdemServico i) {
        return new ItemOrdemServicoResponse(i.getProduto().getId(), i.getProduto().getSku(),
                i.getProduto().getNome(), i.getQuantidade(), i.getPrecoUnitario(), i.getSubtotal());
    }
}
