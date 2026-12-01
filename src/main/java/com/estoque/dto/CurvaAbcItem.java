package com.estoque.dto;

import java.math.BigDecimal;

public record CurvaAbcItem(
        Long produtoId,
        String sku,
        String nome,
        BigDecimal valor,
        BigDecimal percentual,
        BigDecimal percentualAcumulado,
        ClasseAbc classe) {
}
