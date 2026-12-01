package com.estoque.dto;

import com.estoque.model.FormaPagamento;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

/** Como parte do valor devolvido volta ao cliente. */
public record ReembolsoRequest(
        @NotNull FormaPagamento forma,
        @NotNull @Positive @Digits(integer = 12, fraction = 2) BigDecimal valor) {
}
