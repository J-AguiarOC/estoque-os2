package com.estoque.model;

import com.estoque.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProdutoTest {

    private Produto novo() {
        return new Produto("  ab-1 ", " Filtro de óleo ", null, new BigDecimal("10"), new BigDecimal("20"), 2);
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
        p.repor(5);

        assertThatThrownBy(() -> p.baixar(6))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Estoque insuficiente")
                .hasMessageContaining("AB-1");
        assertThat(p.getQuantidadeEstoque()).isEqualTo(5);
    }

    @Test
    void reporEBaixarAtualizamSaldo() {
        Produto p = novo();
        p.repor(10);
        p.baixar(4);
        assertThat(p.getQuantidadeEstoque()).isEqualTo(6);
    }

    @Test
    void quantidadeDeveSerPositiva() {
        Produto p = novo();
        assertThatThrownBy(() -> p.repor(0)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> p.baixar(-1)).isInstanceOf(BusinessException.class);
    }

    @Test
    void abaixoDoMinimoQuandoSaldoMenorOuIgualAoMinimo() {
        Produto p = novo(); // mínimo 2
        p.repor(3);
        assertThat(p.abaixoDoMinimo()).isFalse();
        p.baixar(1);
        assertThat(p.abaixoDoMinimo()).isTrue();
    }
}
