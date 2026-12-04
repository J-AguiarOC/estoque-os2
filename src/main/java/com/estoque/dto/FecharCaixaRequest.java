package com.estoque.dto;

import com.estoque.model.FormaPagamento;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/**
 * Valor contado por forma de pagamento. Forma não informada conta como 0; forma repetida é recusada.
 * Ex.: {"contagens":[{"forma":"DINHEIRO","valorContado":350.00},{"forma":"PIX","valorContado":120.00}]}
 */
public record FecharCaixaRequest(
        @NotEmpty @Valid List<@NotNull Contagem> contagens,
        @Size(max = 255) String observacao) {

    public record Contagem(
            @NotNull FormaPagamento forma,
            // negativo só fora do dinheiro (extrato com estorno): conferido em Caixa.fechar
            @NotNull @Digits(integer = 12, fraction = 2) BigDecimal valorContado) {
    }
}
