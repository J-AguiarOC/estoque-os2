package com.estoque.dto;

import com.estoque.model.StatusVenda;
import com.estoque.model.Venda;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Linha do histórico de vendas: não toca em itens, pagamentos nem devoluções. */
public record VendaResumo(
        Long id,
        Long numero,
        Long caixaId,
        String operador,
        StatusVenda status,
        LocalDateTime dataHora,
        BigDecimal total,
        BigDecimal valorDevolvido) {

    public static VendaResumo from(Venda v) {
        return new VendaResumo(v.getId(), v.getNumero(), v.getCaixa().getId(), v.getOperador().getLogin(),
                v.getStatus(), v.getDataHora(), v.getTotal(), v.getValorDevolvido());
    }
}
