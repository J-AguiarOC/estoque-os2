package com.estoque.dto;

import com.estoque.model.OrdemServico;
import com.estoque.model.StatusOrdemServico;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Linha da listagem: não toca nos itens (evita N+1 e fetch join com paginação). */
public record OrdemServicoResumo(
        Long id,
        String cliente,
        Long clienteId,
        StatusOrdemServico status,
        BigDecimal valorTotal,
        LocalDateTime dataAbertura,
        LocalDateTime dataFechamento) {

    public static OrdemServicoResumo from(OrdemServico os) {
        return new OrdemServicoResumo(os.getId(), os.getCliente(), os.getClienteId(), os.getStatus(),
                os.getValorTotal(), os.getDataAbertura(), os.getDataFechamento());
    }
}
