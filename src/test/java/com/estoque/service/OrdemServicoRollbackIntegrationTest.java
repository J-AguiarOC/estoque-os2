package com.estoque.service;

import com.estoque.dto.ItemOrdemServicoRequest;
import com.estoque.dto.OrdemServicoRequest;
import com.estoque.model.OrigemMovimentacao;
import com.estoque.model.Produto;
import com.estoque.model.StatusOrdemServico;
import com.estoque.model.TipoMovimentacao;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;

/**
 * AUDITORIA #33: a falha acontece DURANTE as baixas (no 2º item), depois que o 1º já foi baixado.
 * A transação inteira volta: o 1º saldo é restaurado, não sobra movimentação e a OS continua aberta.
 * Classe própria porque o spy cria outro contexto do Spring.
 */
class OrdemServicoRollbackIntegrationTest extends IntegrationTestBase {

    @MockitoSpyBean EstoqueService estoqueSpy;

    /** O spy fica atrás do proxy transacional: o stub vai direto nele, sem passar pela transação. */
    private EstoqueService spy() {
        return AopTestUtils.getUltimateTargetObject(estoqueSpy);
    }

    @Test
    void falhaNaSegundaBaixaDesfazAPrimeira() {
        Long p1 = produto("P-1", "1", "2", 10);
        Long p2 = produto("P-2", "1", "2", 10);
        Long os = ordemServicoService.criar(new OrdemServicoRequest("Maria", null, null, List.of(
                new ItemOrdemServicoRequest(p1, new BigDecimal("3"), null),
                new ItemOrdemServicoRequest(p2, new BigDecimal("4"), null)))).id();
        ordemServicoService.iniciar(os);
        long movimentosAntes = movimentacaoRepository.count();

        AtomicInteger chamadas = new AtomicInteger();
        doAnswer(inv -> {
            if (chamadas.incrementAndGet() == 2) {
                throw new IllegalStateException("falha simulada na 2ª baixa");
            }
            return inv.callRealMethod();
        }).when(spy()).aplicar(any(Produto.class), any(TipoMovimentacao.class), any(BigDecimal.class),
                any(BigDecimal.class), any(OrigemMovimentacao.class), any(), anyString());

        assertThatThrownBy(() -> ordemServicoService.finalizar(os, null)).hasMessageContaining("falha simulada");

        assertThat(chamadas.get()).isEqualTo(2); // a 1ª baixa aconteceu de verdade antes da falha
        assertSaldo(p1, "10");
        assertSaldo(p2, "10");
        assertThat(movimentacaoRepository.count()).isEqualTo(movimentosAntes);
        assertThat(ordemServicoService.buscar(os).status()).isEqualTo(StatusOrdemServico.EM_ANDAMENTO);
    }
}
