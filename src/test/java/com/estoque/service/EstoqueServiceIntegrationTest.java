package com.estoque.service;

import com.estoque.dto.MovimentacaoRequest;
import com.estoque.dto.MovimentacaoResponse;
import com.estoque.exception.BusinessException;
import com.estoque.model.OrigemMovimentacao;
import com.estoque.model.Produto;
import com.estoque.model.TipoMovimentacao;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.transaction.support.TransactionTemplate;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class EstoqueServiceIntegrationTest extends IntegrationTestBase {

    @Autowired TransactionTemplate transacao;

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
     * 12 threads tentam retirar 1 unidade de um produto com 5 em estoque. Com a trava (FOR UPDATE), cada
     * uma espera a anterior e enxerga o saldo dela: exatamente 5 conseguem e as outras 7 recebem "Estoque
     * insuficiente" do domínio. Sem a trava, o @Version ou o CHECK barrariam com outro erro (AUDITORIA #4).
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
                } catch (BusinessException e) {
                    if (!e.getMessage().startsWith("Estoque insuficiente")) {
                        throw e;
                    }
                    return false;
                } // qualquer outra exceção (otimista, integridade) sai no f.get e derruba o teste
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

        assertThat(sucessos).isEqualTo(5);
        assertThat(saldo(id)).isNotNegative().isEqualByComparingTo(BigDecimal.valueOf(5 - sucessos));
        assertThat(movimentacaoRepository.count()).isEqualTo(1 + sucessos);
    }

    /** AUDITORIA #18: quem chama aplicar sem ter travado o produto recebe erro, não uma baixa sem trava. */
    @Test
    void aplicarEmProdutoNaoTravadoEhRecusado() {
        Long id = produto("SEM-TRAVA", "10", "20", 5);
        assertThatThrownBy(() -> transacao.executeWithoutResult(t -> {
            Produto lido = produtoRepository.findById(id).orElseThrow();
            estoqueService.aplicar(lido, TipoMovimentacao.SAIDA, BigDecimal.ONE, BigDecimal.TEN,
                    OrigemMovimentacao.MANUAL, null, null);
        })).isInstanceOf(IllegalStateException.class).hasMessageContaining("travado");
        assertSaldo(id, "5");

        transacao.executeWithoutResult(t -> {
            Produto travado = produtoRepository.findByIdForUpdate(id).orElseThrow();
            estoqueService.aplicar(travado, TipoMovimentacao.SAIDA, BigDecimal.ONE, BigDecimal.TEN,
                    OrigemMovimentacao.MANUAL, null, null);
        });
        assertSaldo(id, "4");
    }

    /** AUDITORIA #21: a movimentação guarda quem a fez. */
    @Test
    @WithMockUser(username = "estoquista", roles = "ESTOQUE")
    void movimentacaoGuardaOUsuario() throws Exception {
        Long id = produto("USR-1", "10", "20", 0); // carga sem usuário logado (ex.: rotina interna)
        mvc.perform(post("/api/produtos/{id}/movimentacoes", id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"ENTRADA\",\"quantidade\":3}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.usuario").value("estoquista"));
        mvc.perform(get("/api/produtos/{id}/movimentacoes", id))
                .andExpect(jsonPath("$.content[0].usuario").value("estoquista"));
    }
}
