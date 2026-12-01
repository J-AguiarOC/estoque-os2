package com.estoque.service;

import com.estoque.dto.ItemOrdemServicoRequest;
import com.estoque.dto.MovimentacaoResponse;
import com.estoque.dto.OrdemServicoRequest;
import com.estoque.dto.OrdemServicoResponse;
import com.estoque.exception.BusinessException;
import com.estoque.exception.EstoqueInsuficienteException;
import com.estoque.model.OrigemMovimentacao;
import com.estoque.model.StatusOrdemServico;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrdemServicoIntegrationTest extends IntegrationTestBase {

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
}
