package com.estoque.service;

import com.estoque.dto.ItemOrdemServicoRequest;
import com.estoque.dto.OrdemServicoRequest;
import com.estoque.dto.ProdutoRequest;
import com.estoque.exception.BusinessException;
import com.estoque.model.UnidadeMedida;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Pendência da etapa 7: criar ou alterar uma OS e trocar a unidade do produto não podem se cruzar. Os dois
 * lados travam a linha do produto; aqui a trava é segurada por outra transação e a operação tem de esperar.
 */
class TravaProdutoIntegrationTest extends IntegrationTestBase {

    @Autowired TransactionTemplate transacao;

    private final ExecutorService pool = Executors.newFixedThreadPool(2);

    @AfterEach
    void fecharPool() {
        pool.shutdownNow();
    }

    /** Segura a trava do produto, confere que {@code acao} espera por ela e a solta. */
    private void esperaATravaDoProduto(long produtoId, Runnable acao) throws Exception {
        Future<?> outro = enquanto(() -> produtoRepository.findByIdForUpdate(produtoId).orElseThrow(), acao);
        outro.get(10, TimeUnit.SECONDS);
    }

    /**
     * Roda {@code primeiro} numa transação que fica aberta, dispara {@code acao} (como ADMIN), confere que ela
     * espera ao menos 700 ms e só então confirma a primeira. Devolve o resultado da ação.
     */
    private Future<?> enquanto(Runnable primeiro, Runnable acao) throws Exception {
        CountDownLatch pronto = new CountDownLatch(1);
        CountDownLatch soltar = new CountDownLatch(1);
        Future<?> dono = pool.submit(() -> comoAdmin(() -> transacao.executeWithoutResult(s -> {
            primeiro.run();
            pronto.countDown();
            try {
                soltar.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        })));
        assertThat(pronto.await(10, TimeUnit.SECONDS)).isTrue();
        Future<?> outro = pool.submit(() -> comoAdmin(acao));
        assertThatThrownBy(() -> outro.get(700, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
        soltar.countDown();
        dono.get(10, TimeUnit.SECONDS);
        return outro;
    }

    private static void comoAdmin(Runnable r) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken
                .authenticated("admin", null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
        try {
            r.run();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private static OrdemServicoRequest osCom(long produtoId) {
        return new OrdemServicoRequest("Cliente", "Troca", BigDecimal.ZERO,
                List.of(new ItemOrdemServicoRequest(produtoId, BigDecimal.ONE, null)));
    }

    @Test
    void criarOsEsperaATravaDoProduto() throws Exception {
        long produto = produto("CAB-1", "3.00", "7.00", 10);
        esperaATravaDoProduto(produto, () -> ordemServicoService.criar(osCom(produto)));
    }

    @Test
    void alterarOsEsperaATravaDoProdutoNovo() throws Exception {
        long antigo = produto("CAB-1", "3.00", "7.00", 10);
        long novo = produto("CAB-2", "3.00", "7.00", 10);
        long os = ordemServicoService.criar(osCom(antigo)).id();
        esperaATravaDoProduto(novo, () -> ordemServicoService.atualizar(os, osCom(novo)));
    }

    /**
     * A corrida da pendência: uma OS com o produto está sendo criada (ainda sem commit) e alguém troca a
     * unidade. A troca espera a OS e, ao ver o item, recusa; antes, conferia o item antes da trava e passava.
     */
    @Test
    void trocarAUnidadeEnquantoUmaOsUsaOProdutoEsperaERecusa() throws Exception {
        long produto = produto("FIO-1", "3.00", "7.00", 10);
        Future<?> troca = enquanto(() -> ordemServicoService.criar(osCom(produto)),
                () -> produtoService.atualizar(produto, new ProdutoRequest("FIO-1", "Fio", null,
                        new BigDecimal("3.00"), new BigDecimal("7.00"), null, UnidadeMedida.M)));
        assertThatThrownBy(() -> troca.get(10, TimeUnit.SECONDS))
                .hasCauseInstanceOf(BusinessException.class)
                .hasMessageContaining("Não é possível mudar a unidade");
        assertThat(produtoRepository.findById(produto).orElseThrow().getUnidade()).isEqualTo(UnidadeMedida.UN);
    }
}
