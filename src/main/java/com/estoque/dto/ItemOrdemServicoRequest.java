package com.estoque.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;

/** precoUnitario opcional: se omitido, usa o preço de venda atual do produto. */
public record ItemOrdemServicoRequest(
        @NotNull Long produtoId,
        @NotNull @Positive @Digits(integer = 12, fraction = 3) BigDecimal quantidade,
        @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal precoUnitario) {
}
