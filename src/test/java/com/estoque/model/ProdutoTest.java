package com.estoque.model;

import com.estoque.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProdutoTest {

    private Produto novo() {
        return new Produto("  ab-1 ", " Filtro de óleo ", null, new BigDecimal("10"), new BigDecimal("20"),
                new BigDecimal("2"), UnidadeMedida.UN);
    }

    @Test
    void codigoDeBarrasOpcionalComOitoACatorzeDigitos() {
        Produto p = novo();
        assertThat(p.getCodigoBarras()).isNull();

        p.definirCodigoBarras(" 07891234567895 ");
        assertThat(p.getCodigoBarras()).isEqualTo("07891234567895");
        p.definirCodigoBarras("78912345");
        assertThat(p.getCodigoBarras()).isEqualTo("78912345");
        p.definirCodigoBarras("  ");
        assertThat(p.getCodigoBarras()).isNull();

        for (String invalido : new String[] {"1234567", "123456789012345", "7891234A", "7891-2345"}) {
            assertThatThrownBy(() -> p.definirCodigoBarras(invalido))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("8 a 14 dígitos");
        }
    }

    @Test
    void normalizaSkuNomeEValores() {
        Produto p = novo();
        assertThat(p.getSku()).isEqualTo("AB-1");
        assertThat(p.getNome()).isEqualTo("Filtro de óleo");
        assertThat(p.getPrecoCusto()).hasToString("10.00");
    }

    @Test
    void baixarMaisQueODisponivelLancaExcecaoESemAlterarSaldo() {
        Produto p = novo();
        p.repor(new BigDecimal("5"));

        assertThatThrownBy(() -> p.baixar(new BigDecimal("6")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Estoque insuficiente")
                .hasMessageContaining("AB-1");
        assertThat(p.getQuantidadeEstoque()).isEqualByComparingTo("5");
    }

    @Test
    void reporEBaixarAtualizamSaldo() {
        Produto p = novo();
        p.repor(new BigDecimal("10"));
        p.baixar(new BigDecimal("4"));
        assertThat(p.getQuantidadeEstoque()).isEqualByComparingTo("6");
    }

    @Test
    void quantidadeDeveSerPositiva() {
        Produto p = novo();
        assertThatThrownBy(() -> p.repor(new BigDecimal("0"))).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> p.baixar(new BigDecimal("-1"))).isInstanceOf(BusinessException.class);
    }

    private Produto emKg() {
        return new Produto("FIO-1", "Fio de cobre", null, new BigDecimal("10"), new BigDecimal("20"),
                new BigDecimal("0.5"), UnidadeMedida.KG);
    }

    @Test
    void produtoSemUnidadeEhUN() {
        Produto p = new Produto("X", "X", null, BigDecimal.ONE, BigDecimal.ONE, null, null);
        assertThat(p.getUnidade()).isEqualTo(UnidadeMedida.UN);
        assertThat(p.getEstoqueMinimo()).hasToString("0.000");
    }

    @Test
    void produtoEmKgAceitaFracao() {
        Produto p = emKg();
        p.repor(new BigDecimal("1.25"));
        p.baixar(new BigDecimal("0.375"));
        assertThat(p.getQuantidadeEstoque()).hasToString("0.875");
        assertThat(p.abaixoDoMinimo()).isFalse(); // mínimo 0,500
        p.baixar(new BigDecimal("0.375"));
        assertThat(p.abaixoDoMinimo()).isTrue();
    }

    @Test
    void produtoEmUnRecusaFracaoSemAlterarSaldo() {
        Produto p = novo();
        p.repor(new BigDecimal("2"));
        assertThatThrownBy(() -> p.baixar(new BigDecimal("1.5")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("só aceita quantidade inteira");
        assertThatThrownBy(() -> p.repor(new BigDecimal("0.5"))).isInstanceOf(BusinessException.class);
        assertThat(p.getQuantidadeEstoque()).isEqualByComparingTo("2");
    }

    @Test
    void quantidadeComMaisDeTresCasasEhRecusada() {
        Produto p = emKg();
        assertThatThrownBy(() -> p.repor(new BigDecimal("1.2345")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("3 casas");
    }

    @Test
    void faltaMostraQuantidadesComUnidade() {
        Produto p = emKg();
        p.repor(new BigDecimal("0.75"));
        assertThatThrownBy(() -> p.baixar(BigDecimal.ONE))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("disponível 0,750 KG, solicitado 1,000 KG");
    }

    @Test
    void naoMudaParaUnidadeInteiraComSaldoFracionado() {
        Produto p = emKg();
        p.repor(new BigDecimal("1.5"));
        assertThatThrownBy(() -> p.atualizar("FIO-1", "Fio", null, BigDecimal.ONE, BigDecimal.ONE,
                BigDecimal.ONE, UnidadeMedida.UN))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("fracionado");
        assertThat(p.getUnidade()).isEqualTo(UnidadeMedida.KG);
    }

    @Test
    void unidadeInteiraRecusaMinimoFracionado() {
        assertThatThrownBy(() -> new Produto("X", "X", null, BigDecimal.ONE, BigDecimal.ONE,
                new BigDecimal("0.5"), UnidadeMedida.UN))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void mudaParaUnidadeInteiraQuandoSaldoEhInteiro() {
        Produto p = emKg();
        p.repor(new BigDecimal("2"));
        p.atualizar("FIO-1", "Fio", null, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, UnidadeMedida.UN);
        assertThat(p.getUnidade()).isEqualTo(UnidadeMedida.UN);
    }

    @Test
    void abaixoDoMinimoQuandoSaldoMenorOuIgualAoMinimo() {
        Produto p = novo(); // mínimo 2
        p.repor(new BigDecimal("3"));
        assertThat(p.abaixoDoMinimo()).isFalse();
        p.baixar(new BigDecimal("1"));
        assertThat(p.abaixoDoMinimo()).isTrue();
    }
}
