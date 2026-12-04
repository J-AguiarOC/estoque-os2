package com.estoque.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;

/**
 * precoUnitario opcional: se omitido, o item que já está na OS mantém o preço gravado e o item novo usa
 * o preço de venda atual do produto. Preço diferente do cadastro e do gravado: só o ADMIN.
 */
public record ItemOrdemServicoRequest(
        @NotNull Long produtoId,
        @NotNull @Positive @DecimalMax("1000000") @Digits(integer = 12, fraction = 3) BigDecimal quantidade,
        @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal precoUnitario) {
}
