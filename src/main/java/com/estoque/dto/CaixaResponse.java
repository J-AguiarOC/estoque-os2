package com.estoque.dto;

import com.estoque.model.Caixa;
import com.estoque.model.ConferenciaCaixa;
import com.estoque.model.FormaPagamento;
import com.estoque.model.MovimentoCaixa;
import com.estoque.model.StatusCaixa;
import com.estoque.model.TipoMovimentoCaixa;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Detalhe do caixa. Esperado, contado e diferença só existem depois do fechamento
 * (fechamento cego: o operador conta sem ver antes quanto deveria haver).
 * <p>
 * O fechamento cego desestimula, mas não impede, que o operador saiba o esperado (AUDITORIA #62): ele vê
 * as próprias vendas no histórico e a sangria acima do dinheiro em caixa é recusada. A garantia está na
 * conferência do ADMIN, que vê esperado × contado por forma depois do fechamento.
 */
public record CaixaResponse(
        Long id,
        String operador,
        StatusCaixa status,
        BigDecimal fundoTroco,
        LocalDateTime dataAbertura,
        LocalDateTime dataFechamento,
        String fechadoPor,
        String observacaoFechamento,
        BigDecimal totalEsperado,
        BigDecimal totalContado,
        BigDecimal diferenca,
        List<Movimento> movimentos,
        List<Conferencia> conferencias) {

    public record Movimento(Long id, TipoMovimentoCaixa tipo, BigDecimal valor, String motivo, String usuario,
                            LocalDateTime dataHora) {
        static Movimento from(MovimentoCaixa m) {
            return new Movimento(m.getId(), m.getTipo(), m.getValor(), m.getMotivo(), m.getUsuarioLogin(),
                    m.getDataHora());
        }
    }

    /** diferenca = valorContado - valorEsperado (positiva: sobra; negativa: falta). */
    public record Conferencia(FormaPagamento forma, BigDecimal valorEsperado, BigDecimal valorContado,
                              BigDecimal diferenca) {
        static Conferencia from(ConferenciaCaixa c) {
            return new Conferencia(c.getFormaPagamento(), c.getValorEsperado(), c.getValorContado(),
                    c.getDiferenca());
        }
    }

    public static CaixaResponse from(Caixa c) {
        return new CaixaResponse(c.getId(), c.getOperador().getLogin(), c.getStatus(), c.getFundoTroco(),
                c.getDataAbertura(), c.getDataFechamento(), c.getFechadoPor(), c.getObservacaoFechamento(),
                c.getTotalEsperado(), c.getTotalContado(), c.getDiferenca(),
                c.getMovimentos().stream().map(Movimento::from).toList(),
                c.getConferencias().stream().map(Conferencia::from).toList());
    }
}
