package com.estoque.dto;

import com.estoque.model.AcaoAuditada;
import com.estoque.model.Auditoria;

import java.time.LocalDateTime;

public record AuditoriaResponse(
        Long id,
        LocalDateTime dataHora,
        String usuario,
        AcaoAuditada acao,
        String entidade,
        Long entidadeId,
        String campo,
        String valorAnterior,
        String valorNovo,
        String detalhe) {

    public static AuditoriaResponse from(Auditoria a) {
        return new AuditoriaResponse(a.getId(), a.getDataHora(), a.getUsuarioLogin(), a.getAcao(), a.getEntidade(),
                a.getEntidadeId(), a.getCampo(), a.getValorAnterior(), a.getValorNovo(), a.getDetalhe());
    }
}
