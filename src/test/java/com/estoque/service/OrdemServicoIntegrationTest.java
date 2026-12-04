package com.estoque.service;

import com.estoque.dto.ItemOrdemServicoRequest;
import com.estoque.dto.MovimentacaoResponse;
import com.estoque.dto.OrdemServicoRequest;
import com.estoque.dto.OrdemServicoResponse;
import com.estoque.dto.OrdemServicoResumo;
import com.estoque.exception.BusinessException;
import com.estoque.exception.CampoInvalidoException;
import com.estoque.exception.EstoqueInsuficienteException;
import com.estoque.exception.NotFoundException;
import com.estoque.model.Cliente;
import com.estoque.model.OrigemMovimentacao;
import com.estoque.model.StatusOrdemServico;
import com.estoque.repository.ClienteRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.test.context.support.WithMockUser;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Chamadas diretas ao serviço; o usuário padrão é o ADMIN (preço manual só dele). */
@WithMockUser(username = "admin", roles = "ADMIN")
class OrdemServicoIntegrationTest extends IntegrationTestBase {

    @Autowired ClienteRepository clientes;

    private static OrdemServicoService.Filtro filtro(StatusOrdemServico status, String q, LocalDate de, LocalDate ate,
                                                     Long clienteId) {
        return new OrdemServicoService.Filtro(status, q, de, ate, clienteId);
    }

    private List<Long> ids(OrdemServicoService.Filtro f) {
        return ordemServicoService.listar(f, PageRequest.of(0, 50)).getContent().stream()
                .map(OrdemServicoResumo::id).toList();
    }

    private OrdemServicoResponse abrirOs(Long p1, int q1, Long p2, int q2) {
        return ordemServicoService.criar(new OrdemServicoRequest("Maria", "Barulho no freio", new BigDecimal("80"),
                List.of(new ItemOrdemServicoRequest(p1, BigDecimal.valueOf(q1), null),                       // preço = venda (100)
                        new ItemOrdemServicoRequest(p2, BigDecimal.valueOf(q2), new BigDecimal("12.50")))));  // preço informado
    }

    @Test
    void fluxoCompletoBaixaOEstoqueSoNaFinalizacao() {
        Long p1 = produto("P-1", "50", "100", 10);
        Long p2 = produto("P-2", "5", "10", 3);

        OrdemServicoResponse os = abrirOs(p1, 2, p2, 3);
        assertThat(os.status()).isEqualTo(StatusOrdemServico.ABERTA);
        assertThat(os.valorTotal()).isEqualByComparingTo("317.50"); // 80 + 2x100 + 3x12,50
        assertThat(os.valorPecas()).isEqualByComparingTo("237.50");
        assertSaldo(p1, "10"); // nada baixou ainda

        ordemServicoService.iniciar(os.id());
        OrdemServicoResponse fin = ordemServicoService.finalizar(os.id(), "Troca de pastilhas");

        assertThat(fin.status()).isEqualTo(StatusOrdemServico.FINALIZADA);
        assertThat(fin.solucao()).isEqualTo("Troca de pastilhas");
        assertSaldo(p1, "8");
        assertSaldo(p2, "0");

        List<MovimentacaoResponse> historico = estoqueService.historico(p1, PageRequest.of(0, 10)).getContent();
        assertThat(historico.get(0).origem()).isEqualTo(OrigemMovimentacao.ORDEM_SERVICO);
        assertThat(historico.get(0).ordemServicoId()).isEqualTo(os.id());
    }

    @Test
    void finalizarSemEstoqueSuficienteDesfazTudoEListaOQueFalta() {
        Long p1 = produto("P-1", "50", "100", 10);
        Long p2 = produto("P-2", "5", "10", 1);
        OrdemServicoResponse os = abrirOs(p1, 2, p2, 2); // P-2 não tem 2
        ordemServicoService.iniciar(os.id());

        assertThatThrownBy(() -> ordemServicoService.finalizar(os.id(), null))
                .isInstanceOf(EstoqueInsuficienteException.class)
                .hasMessageContaining("P-2")
                .satisfies(e -> assertThat(((EstoqueInsuficienteException) e).getFaltas())
                        .singleElement()
                        .satisfies(f -> {
                            assertThat(f.produtoId()).isEqualTo(p2);
                            assertThat(f.disponivel()).isEqualByComparingTo("1");
                            assertThat(f.necessario()).isEqualByComparingTo("2");
                        }));

        assertSaldo(p1, "10"); // tudo ou nada: P-1 também não foi baixado
        assertSaldo(p2, "1");
        assertThat(ordemServicoService.buscar(os.id()).status()).isEqualTo(StatusOrdemServico.EM_ANDAMENTO);
    }

    @Test
    void cancelarNaoMexeNoEstoqueEImpedeFinalizacao() {
        Long p1 = produto("P-1", "50", "100", 10);
        Long p2 = produto("P-2", "5", "10", 10);
        OrdemServicoResponse os = abrirOs(p1, 2, p2, 2);

        ordemServicoService.cancelar(os.id());

        assertSaldo(p1, "10");
        assertThatThrownBy(() -> ordemServicoService.finalizar(os.id(), null)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> ordemServicoService.iniciar(os.id())).isInstanceOf(BusinessException.class);
    }

    @Test
    void atualizarSubstituiItensERecalculaTotal() {
        Long p1 = produto("P-1", "50", "100", 10);
        Long p2 = produto("P-2", "5", "10", 10);
        Long p3 = produto("P-3", "1", "2", 10);
        OrdemServicoResponse os = abrirOs(p1, 2, p2, 3);

        // P-1 muda de quantidade, P-2 sai, P-3 entra
        OrdemServicoResponse atualizada = ordemServicoService.atualizar(os.id(),
                new OrdemServicoRequest("Maria", "Barulho no freio", BigDecimal.ZERO,
                        List.of(new ItemOrdemServicoRequest(p1, new BigDecimal("1"), null), new ItemOrdemServicoRequest(p3, new BigDecimal("5"), null))));

        assertThat(atualizada.itens()).extracting("sku").containsExactlyInAnyOrder("P-1", "P-3");
        assertThat(atualizada.valorTotal()).isEqualByComparingTo("110.00"); // 1x100 + 5x2
        assertThat(ordemServicoService.buscar(os.id()).itens()).hasSize(2); // persistido
    }

    @Test
    void osComProdutoInexistenteOuInativoEhRejeitada() {
        Long p1 = produto("P-1", "50", "100", 0);
        produtoService.inativar(p1);

        assertThatThrownBy(() -> ordemServicoService.criar(new OrdemServicoRequest("Maria", null, null,
                List.of(new ItemOrdemServicoRequest(p1, new BigDecimal("1"), null)))))
                .isInstanceOf(BusinessException.class).hasMessageContaining("inativo");
    }
    @Test
    void osComClienteDoCadastroGuardaONomeEOId() {
        Cliente c = clientes.save(new Cliente("João da Silva", null, null, null));

        OrdemServicoResponse os = ordemServicoService.criar(
                new OrdemServicoRequest("nome digitado é ignorado", null, null, List.of(), c.getId()));

        assertThat(os.clienteId()).isEqualTo(c.getId());
        assertThat(os.cliente()).isEqualTo("João da Silva");
    }

    @Test
    void clienteInativoOuInexistenteOuAusenteEhRecusado() {
        Cliente inativo = new Cliente("Inativo", null, null, null);
        inativo.inativar();
        Long idInativo = clientes.save(inativo).getId();

        assertThatThrownBy(() -> ordemServicoService.criar(new OrdemServicoRequest(null, null, null, List.of(), idInativo)))
                .isInstanceOf(BusinessException.class).hasMessageContaining("inativo");
        assertThatThrownBy(() -> ordemServicoService.criar(new OrdemServicoRequest(null, null, null, List.of(), 999_999L)))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> ordemServicoService.criar(new OrdemServicoRequest(" ", null, null, List.of(), null)))
                .isInstanceOf(CampoInvalidoException.class);
    }

    @Test
    void clienteInativadoDepoisNaoTravaAEdicaoDaOsDele() {
        Cliente c = clientes.save(new Cliente("Maria", null, null, null));
        OrdemServicoResponse os = ordemServicoService.criar(new OrdemServicoRequest(null, null, null, List.of(), c.getId()));
        c.inativar();
        clientes.save(c);

        OrdemServicoResponse editada = ordemServicoService.atualizar(os.id(),
                new OrdemServicoRequest(null, "Agora com problema", null, List.of(), c.getId()));
        assertThat(editada.descricaoProblema()).isEqualTo("Agora com problema");
    }

    @Test
    void editarSemPrecoNaoReprecificaItemJaExistente() {
        Long p1 = produto("P-1", "50", "100", 10);
        OrdemServicoResponse os = ordemServicoService.criar(new OrdemServicoRequest("Maria", null, null,
                List.of(new ItemOrdemServicoRequest(p1, BigDecimal.ONE, null))));
        jdbc.update("UPDATE produtos SET preco_venda = 130 WHERE id = ?", p1); // o produto subiu depois

        Long p2 = produto("P-2", "5", "10", 10);
        OrdemServicoResponse editada = ordemServicoService.atualizar(os.id(), new OrdemServicoRequest("Maria", null, null,
                List.of(new ItemOrdemServicoRequest(p1, BigDecimal.ONE, null),
                        new ItemOrdemServicoRequest(p2, BigDecimal.ONE, null))));

        assertThat(editada.itens()).filteredOn(i -> i.produtoId().equals(p1)).singleElement()
                .satisfies(i -> assertThat(i.precoUnitario()).isEqualByComparingTo("100.00")); // AUDITORIA #2
        assertThat(editada.valorTotal()).isEqualByComparingTo("110.00");
    }

    @Test
    @WithMockUser(username = "vendedor", roles = "VENDAS")
    void soOAdminMudaOPrecoDaPeca() {
        Long p1 = produto("P-1", "50", "100", 10);

        assertThatThrownBy(() -> ordemServicoService.criar(new OrdemServicoRequest("Maria", null, null,
                List.of(new ItemOrdemServicoRequest(p1, BigDecimal.ONE, BigDecimal.ZERO)))))
                .isInstanceOf(BusinessException.class).hasMessageContaining("Só o ADMIN");

        // o preço do cadastro, informado explicitamente, continua aceito
        OrdemServicoResponse os = ordemServicoService.criar(new OrdemServicoRequest("Maria", null, null,
                List.of(new ItemOrdemServicoRequest(p1, BigDecimal.ONE, new BigDecimal("100.00")))));
        assertThat(os.valorTotal()).isEqualByComparingTo("100.00");
    }

    @Test
    void listaFiltraPorNomeNumeroSituacaoPeriodoECliente() {
        Cliente c = clientes.save(new Cliente("Carlos Souza", null, null, null));
        Long maria = ordemServicoService.criar(new OrdemServicoRequest("Maria Lima", null, null, List.of())).id();
        Long carlos = ordemServicoService.criar(new OrdemServicoRequest(null, null, null, List.of(), c.getId())).id();
        ordemServicoService.iniciar(carlos);
        LocalDate hoje = LocalDate.now();

        assertThat(ids(filtro(null, "lima", null, null, null))).containsExactly(maria);
        assertThat(ids(filtro(null, String.valueOf(carlos), null, null, null))).containsExactly(carlos);
        assertThat(ids(filtro(StatusOrdemServico.EM_ANDAMENTO, null, null, null, null))).containsExactly(carlos);
        assertThat(ids(filtro(null, null, null, null, c.getId()))).containsExactly(carlos);
        assertThat(ids(filtro(null, "  ", hoje, hoje, null))).containsExactlyInAnyOrder(maria, carlos);
        assertThat(ids(filtro(null, null, hoje.plusDays(1), null, null))).isEmpty();
        assertThatThrownBy(() -> ids(filtro(null, null, hoje, hoje.minusDays(1), null)))
                .isInstanceOf(CampoInvalidoException.class);
    }

    @Test
    void buscaPorNomeTrataCuringasComoTexto() {
        Long cem = ordemServicoService.criar(new OrdemServicoRequest("Oficina 100% Auto", null, null, List.of())).id();
        ordemServicoService.criar(new OrdemServicoRequest("Maria", null, null, List.of()));

        assertThat(ids(filtro(null, "%", null, null, null))).containsExactly(cem);
        assertThat(ids(filtro(null, "_", null, null, null))).isEmpty();
        assertThat(ids(filtro(null, "!", null, null, null))).isEmpty();
    }

    /**
     * AUDITORIA #5: duas OS disputam os mesmos produtos (itens em ordem inversa) e são finalizadas ao mesmo
     * tempo. Sem deadlock: uma conclui, a outra vê o saldo já baixado e recebe a lista do que falta.
     */
    @Test
    void finalizacoesConcorrentesNaoTravamNemDeixamSaldoNegativo() throws Exception {
        Long p1 = produto("P-1", "1", "2", 3);
        Long p2 = produto("P-2", "1", "2", 3);
        Long a = ordemServicoService.criar(new OrdemServicoRequest("A", null, null, List.of(
                new ItemOrdemServicoRequest(p1, new BigDecimal("2"), null),
                new ItemOrdemServicoRequest(p2, new BigDecimal("2"), null)))).id();
        Long b = ordemServicoService.criar(new OrdemServicoRequest("B", null, null, List.of(
                new ItemOrdemServicoRequest(p2, new BigDecimal("2"), null),
                new ItemOrdemServicoRequest(p1, new BigDecimal("2"), null)))).id();
        ordemServicoService.iniciar(a);
        ordemServicoService.iniciar(b);

        CountDownLatch largada = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<Boolean>> resultados = new ArrayList<>();
            for (Long os : List.of(a, b)) {
                resultados.add(pool.submit(() -> {
                    largada.await();
                    try {
                        ordemServicoService.finalizar(os, null);
                        return true;
                    } catch (EstoqueInsuficienteException e) {
                        return false;
                    }
                }));
            }
            largada.countDown();
            int concluidas = 0;
            for (Future<Boolean> r : resultados) {
                if (r.get(30, TimeUnit.SECONDS)) {
                    concluidas++;
                }
            }
            assertThat(concluidas).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
        assertSaldo(p1, "1");
        assertSaldo(p2, "1");
    }
}
