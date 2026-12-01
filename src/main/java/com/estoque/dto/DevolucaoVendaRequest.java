package com.estoque.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/**
 * Devolução parcial (só ADMIN). {@code reembolsos} é opcional se a venda foi paga numa forma só;
 * informado, precisa somar exatamente o valor devolvido.
 */
public record DevolucaoVendaRequest(
        @NotBlank @Size(max = 255) String motivo,
        @NotEmpty @Size(max = 200) @Valid List<Item> itens,
        @Size(max = 10) @Valid List<ReembolsoRequest> reembolsos) {

    public record Item(
            @NotNull Long produtoId,
            @NotNull @Positive @Digits(integer = 12, fraction = 3) BigDecimal quantidade) {
    }
}
