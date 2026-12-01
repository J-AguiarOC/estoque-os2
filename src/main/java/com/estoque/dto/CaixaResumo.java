package com.estoque.dto;

import com.estoque.model.Caixa;
import com.estoque.model.StatusCaixa;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Linha da listagem: não toca em movimentos nem conferências. */
public record CaixaResumo(
        Long id,
        String operador,
        StatusCaixa status,
        BigDecimal fundoTroco,
        LocalDateTime dataAbertura,
        LocalDateTime dataFechamento,
        BigDecimal diferenca) {

    public static CaixaResumo from(Caixa c) {
        return new CaixaResumo(c.getId(), c.getOperador().getLogin(), c.getStatus(), c.getFundoTroco(),
                c.getDataAbertura(), c.getDataFechamento(), c.getDiferenca());
    }
}
