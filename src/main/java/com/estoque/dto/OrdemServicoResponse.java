package com.estoque.dto;

import com.estoque.model.OrdemServico;
import com.estoque.model.StatusOrdemServico;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Detalhe completo (com itens). */
public record OrdemServicoResponse(
        Long id,
        String cliente,
        Long clienteId,
        String descricaoProblema,
        String solucao,
        StatusOrdemServico status,
        BigDecimal valorMaoDeObra,
        BigDecimal valorPecas,
        BigDecimal valorTotal,
        LocalDateTime dataAbertura,
        LocalDateTime dataFechamento,
        List<ItemOrdemServicoResponse> itens) {

    public static OrdemServicoResponse from(OrdemServico os) {
        return new OrdemServicoResponse(os.getId(), os.getCliente(), os.getClienteId(), os.getDescricaoProblema(),
                os.getSolucao(), os.getStatus(), os.getValorMaoDeObra(),
                os.getValorTotal().subtract(os.getValorMaoDeObra()), os.getValorTotal(),
                os.getDataAbertura(), os.getDataFechamento(),
                os.getItens().stream().map(ItemOrdemServicoResponse::from).toList());
    }
}
