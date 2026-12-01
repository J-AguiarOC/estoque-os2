package com.estoque.dto;

import java.math.BigDecimal;

/** Valor total de saídas de um produto no período (resultado da query da Curva ABC). */
public record ConsumoProduto(Long produtoId, String sku, String nome, BigDecimal valor) {
}
