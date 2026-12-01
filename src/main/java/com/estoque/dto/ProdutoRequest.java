package com.estoque.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** O estoque NÃO é informado aqui: ele só muda por movimentações. */
public record ProdutoRequest(
        @NotBlank @Size(max = 50) String sku,
        @NotBlank @Size(max = 120) String nome,
        @Size(max = 255) String descricao,
        @NotNull @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal precoCusto,
        @NotNull @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal precoVenda,
        @PositiveOrZero Integer estoqueMinimo) {
}
