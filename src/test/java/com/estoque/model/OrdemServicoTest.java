package com.estoque.model;

import com.estoque.exception.BusinessException;
import com.estoque.model.OrdemServico.NovoItem;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrdemServicoTest {

    private static Produto produto(long id, String sku) {
        Produto p = new Produto(sku, "Produto " + sku, null, BigDecimal.TEN, new BigDecimal("20"), null, null);
        ReflectionTestUtils.setField(p, "id", id);
        return p;
    }

    private static OrdemServico os(NovoItem... itens) {
        return OrdemServico.abrir("Maria", "Barulho", new BigDecimal("50"), List.of(itens));
    }

    @Test
    void abrirCalculaTotalComMaoDeObraMaisPecas() {
        OrdemServico os = os(new NovoItem(produto(1, "A"), new BigDecimal("2"), new BigDecimal("20")),
                new NovoItem(produto(2, "B"), new BigDecimal("1"), new BigDecimal("5.50")));

        assertThat(os.getStatus()).isEqualTo(StatusOrdemServico.ABERTA);
        assertThat(os.getValorTotal()).isEqualByComparingTo("95.50"); // 50 + 40 + 5,50
    }

    @Test
    void naoPermiteProdutoRepetido() {
        Produto a = produto(1, "A");
        assertThatThrownBy(() -> os(new NovoItem(a, new BigDecimal("1"), BigDecimal.ONE), new NovoItem(a, new BigDecimal("2"), BigDecimal.ONE)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("repetido");
    }

    @Test
    void fluxoValidoAteFinalizar() {
        OrdemServico os = os();
        os.iniciar();
        os.aguardarPecas();
        os.iniciar();
        os.finalizar("  Troca feita ");

        assertThat(os.getStatus()).isEqualTo(StatusOrdemServico.FINALIZADA);
        assertThat(os.getSolucao()).isEqualTo("Troca feita");
        assertThat(os.getDataFechamento()).isNotNull();
    }

    @Test
    void naoFinalizaSemIniciar() {
        assertThatThrownBy(() -> os().finalizar(null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("transição inválida");
    }

    @Test
    void osEncerradaNaoMudaMais() {
        OrdemServico cancelada = os();
        cancelada.cancelar();
        assertThatThrownBy(cancelada::iniciar).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> cancelada.atualizar("X", null, BigDecimal.ZERO, List.of()))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void osFinalizadaTambemNaoMudaMais() {
        OrdemServico finalizada = os();
        finalizada.iniciar();
        finalizada.finalizar(null);
        assertThatThrownBy(finalizada::cancelar).isInstanceOf(BusinessException.class);
        assertThatThrownBy(finalizada::aguardarPecas).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> finalizada.atualizar("X", null, BigDecimal.ZERO, List.of()))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void itemSemPrecoUsaOCadastroQuandoNovoEMantemOGravadoQuandoJaExiste() {
        Produto a = produto(1, "A"); // preço de venda 20
        OrdemServico os = os(new NovoItem(a, new BigDecimal("1"), null));
        assertThat(os.getItens().get(0).getPrecoUnitario()).isEqualByComparingTo("20.00");

        ReflectionTestUtils.setField(a, "precoVenda", new BigDecimal("35")); // o produto subiu depois da abertura
        os.atualizar("Maria corrigida", null, new BigDecimal("50"), List.of(new NovoItem(a, new BigDecimal("2"), null)));

        assertThat(os.getItens().get(0).getPrecoUnitario()).isEqualByComparingTo("20.00"); // AUDITORIA #2
        assertThat(os.getValorTotal()).isEqualByComparingTo("90.00"); // 50 + 2x20
    }

    @Test
    void clienteEmBrancoEhRecusadoEClienteDoCadastroFicaGuardado() {
        assertThatThrownBy(() -> OrdemServico.abrir("  ", null, BigDecimal.ZERO, List.of()))
                .isInstanceOf(BusinessException.class);

        OrdemServico os = OrdemServico.abrir(7L, " Maria ", null, BigDecimal.ZERO, List.of());
        assertThat(os.getClienteId()).isEqualTo(7L);
        assertThat(os.getCliente()).isEqualTo("Maria");
    }

    @Test
    void valoresAcimaDasColunasDao422EmVezDeEstourarNoBanco() {
        Produto caro = produto(1, "A");
        assertThatThrownBy(() -> os(new NovoItem(caro, new BigDecimal("1000"), new BigDecimal("9999999999.99"))))
                .isInstanceOf(BusinessException.class).hasMessageContaining("Subtotal");
        NovoItem metade = new NovoItem(caro, new BigDecimal("1"), new BigDecimal("600000000000"));
        NovoItem outra = new NovoItem(produto(2, "B"), new BigDecimal("1"), new BigDecimal("600000000000"));
        assertThatThrownBy(() -> os(metade, outra))
                .isInstanceOf(BusinessException.class).hasMessageContaining("Total da OS");
    }

    @Test
    void atualizarSincronizaItensEReclaculaTotal() {
        Produto a = produto(1, "A");
        Produto b = produto(2, "B");
        Produto c = produto(3, "C");
        OrdemServico os = os(new NovoItem(a, new BigDecimal("1"), new BigDecimal("10")), new NovoItem(b, new BigDecimal("1"), new BigDecimal("10")));

        // A muda de quantidade, B sai, C entra
        os.atualizar("Maria", null, new BigDecimal("0"),
                List.of(new NovoItem(a, new BigDecimal("3"), new BigDecimal("10")), new NovoItem(c, new BigDecimal("2"), new BigDecimal("5"))));

        assertThat(os.getItens()).extracting(i -> i.getProduto().getSku()).containsExactlyInAnyOrder("A", "C");
        assertThat(os.getValorTotal()).isEqualByComparingTo("40.00"); // 30 + 10
    }
}
