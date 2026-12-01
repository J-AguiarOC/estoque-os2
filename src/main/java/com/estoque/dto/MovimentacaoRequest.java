package com.estoque.dto;

import com.estoque.model.TipoMovimentacao;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * precoUnitario é opcional: se omitido, usa o preço de custo (ENTRADA) ou o de venda (SAIDA).
 */
public record MovimentacaoRequest(
        @NotNull TipoMovimentacao tipo,
        @NotNull @Positive @Digits(integer = 12, fraction = 3) BigDecimal quantidade,
        @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal precoUnitario,
        @Size(max = 255) String observacao) {
}
