package com.estoque.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Cancelamento total (só ADMIN). {@code reembolsos} é opcional: omitido, o dinheiro volta nas mesmas
 * formas em que foi pago; informado, precisa somar exatamente o valor devolvido.
 */
public record CancelamentoVendaRequest(
        @NotBlank @Size(max = 255) String motivo,
        @Size(max = 10) @Valid List<ReembolsoRequest> reembolsos) {
}
