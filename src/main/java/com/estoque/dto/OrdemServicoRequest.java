package com.estoque.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/**
 * {@code clienteId} opcional: com ele, o nome vem do cadastro e {@code cliente} é ignorado; sem ele,
 * {@code cliente} (texto livre) é obrigatório.
 */
public record OrdemServicoRequest(
        @Size(max = 150) String cliente,
        @Size(max = 500) String descricaoProblema,
        @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal valorMaoDeObra,
        @Size(max = 200) List<@NotNull @Valid ItemOrdemServicoRequest> itens,
        Long clienteId) {

    /** OS com cliente em texto livre. */
    public OrdemServicoRequest(String cliente, String descricaoProblema, BigDecimal valorMaoDeObra,
                               List<ItemOrdemServicoRequest> itens) {
        this(cliente, descricaoProblema, valorMaoDeObra, itens, null);
    }
}
