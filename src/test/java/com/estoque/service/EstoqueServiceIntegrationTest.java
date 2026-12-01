package com.estoque.service;

import com.estoque.dto.MovimentacaoRequest;
import com.estoque.dto.MovimentacaoResponse;
import com.estoque.exception.BusinessException;
import com.estoque.model.TipoMovimentacao;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EstoqueServiceIntegrationTest extends IntegrationTestBase {

    @Test
    void saidaMaiorQueOEstoqueEhRejeitadaSemEfeitoColateral() {
        Long id = produto("A-1", "10", "20", 5);

        assertThatThrownBy(() -> saida(id, 6, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Estoque insuficiente");

        assertSaldo(id, "5");
        assertThat(movimentacaoRepository.count()).isEqualTo(1); // só a carga inicial
    }

    @Test
    void movimentacoesAtualizamSaldoEGuardamHistoricoComPrecoPadrao() {
        Long id = produto("A-1", "10", "20", 0);

        entrada(id, 8);   // preço padrão da entrada = custo (10)
        saida(id, 3, null); // preço padrão da saída = venda (20)

        assertSaldo(id, "5");
        List<MovimentacaoResponse> historico = estoqueService.historico(id, PageRequest.of(0, 10)).getContent();
        assertThat(historico).hasSize(2);
        MovimentacaoResponse ultima = historico.get(0); // mais recente primeiro
        assertThat(ultima.tipo()).isEqualTo(TipoMovimentacao.SAIDA);
        assertThat(ultima.precoUnitario()).isEqualByComparingTo("20");
        assertThat(ultima.valorTotal()).isEqualByComparingTo("60");
        assertThat(ultima.saldoApos()).isEqualByComparingTo("5");
    }

    /**
     * 12 threads tentam retirar 1 unidade de um produto com 5 em estoque.
     * Invariantes que NUNCA podem ser quebradas, mesmo sob concorrência:
     * saldo >= 0, e saldo final = 5 - saídas bem-sucedidas.
     */
    @Test
    void saidasConcorrentesNuncaDeixamOEstoqueNegativo() throws Exception {
        Long id = produto("CONC-1", "10", "20", 5);
        int tentativas = 12;

        ExecutorService pool = Executors.newFixedThreadPool(tentativas);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Boolean>> resultados = new ArrayList<>();
        for (int i = 0; i < tentativas; i++) {
            resultados.add(pool.submit(() -> {
                largada.await();
                try {
                    estoqueService.registrar(id, new MovimentacaoRequest(TipoMovimentacao.SAIDA, BigDecimal.ONE, BigDecimal.TEN, null));
                    return true;
                } catch (RuntimeException e) {
                    return false;
                }
            }));
        }
        largada.countDown();
        int sucessos = 0;
        for (Future<Boolean> f : resultados) {
            if (f.get(30, TimeUnit.SECONDS)) {
                sucessos++;
            }
        }
        pool.shutdown();

        assertThat(sucessos).isBetween(1, 5);
        assertThat(saldo(id)).isNotNegative().isEqualByComparingTo(BigDecimal.valueOf(5 - sucessos));
        assertThat(movimentacaoRepository.count()).isEqualTo(1 + sucessos);
    }
}
