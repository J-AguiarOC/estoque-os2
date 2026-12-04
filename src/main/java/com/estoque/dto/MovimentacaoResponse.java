package com.estoque.dto;

import com.estoque.model.MovimentacaoEstoque;
import com.estoque.model.OrigemMovimentacao;
import com.estoque.model.TipoMovimentacao;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record MovimentacaoResponse(
        Long id,
        Long produtoId,
        TipoMovimentacao tipo,
        OrigemMovimentacao origem,
        BigDecimal quantidade,
        @Custo BigDecimal precoUnitario, // ENTRADA (e saída manual) pode estar a preço de custo
        @Custo BigDecimal valorTotal,
        BigDecimal saldoApos,
        Long ordemServicoId,
        Long vendaId,
        String observacao,
        String usuario,
        LocalDateTime dataMovimentacao) {

    public static MovimentacaoResponse from(MovimentacaoEstoque m) {
        return new MovimentacaoResponse(m.getId(), m.getProduto().getId(), m.getTipo(), m.getOrigem(),
                m.getQuantidade(), m.getPrecoUnitario(), m.getValorTotal(), m.getSaldoApos(),
                m.getOrdemServicoId(), m.getVendaId(), m.getObservacao(), m.getUsuarioLogin(),
                m.getDataMovimentacao());
    }
}
