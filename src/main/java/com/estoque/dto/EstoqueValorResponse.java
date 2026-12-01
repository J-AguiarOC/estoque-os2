package com.estoque.dto;

import java.math.BigDecimal;
import java.util.List;

public record EstoqueValorResponse(
        @Custo BigDecimal totalCusto,
        BigDecimal totalVenda,
        @Custo BigDecimal margemPotencial,
        List<EstoqueValorItem> itens) {
}
