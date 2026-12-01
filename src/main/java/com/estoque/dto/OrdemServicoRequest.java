package com.estoque.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

public record OrdemServicoRequest(
        @NotBlank @Size(max = 150) String cliente,
        @Size(max = 500) String descricaoProblema,
        @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal valorMaoDeObra,
        @Valid List<ItemOrdemServicoRequest> itens) {
}
