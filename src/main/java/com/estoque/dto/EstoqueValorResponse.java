package com.estoque.dto;

import java.math.BigDecimal;
import java.util.List;

public record EstoqueValorResponse(
        BigDecimal totalCusto,
        BigDecimal totalVenda,
        BigDecimal margemPotencial,
        List<EstoqueValorItem> itens) {
}
