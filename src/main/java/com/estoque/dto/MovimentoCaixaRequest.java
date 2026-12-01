package com.estoque.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** Sangria ou suprimento: o motivo é obrigatório. */
public record MovimentoCaixaRequest(
        @NotNull @Positive @Digits(integer = 10, fraction = 2) BigDecimal valor,
        @NotBlank @Size(max = 255) String motivo) {
}
