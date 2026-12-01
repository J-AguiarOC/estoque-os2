package com.estoque.util;

import com.estoque.exception.BusinessException;
import com.estoque.model.UnidadeMedida;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class QuantidadeTest {

    @Test
    void padronizaEmTresCasas() {
        assertThat(Quantidade.de(new BigDecimal("2"))).hasToString("2.000");
        assertThat(Quantidade.de(new BigDecimal("1.25"))).hasToString("1.250");
        assertThat(Quantidade.de((BigDecimal) null)).hasToString("0.000");
    }

    @Test
    void zerosAlemDaTerceiraCasaSaoAceitos() {
        assertThat(Quantidade.de(new BigDecimal("1.5000"))).hasToString("1.500");
    }

    @Test
    void recusaMaisDeTresCasasEmVezDeArredondar() {
        assertThatThrownBy(() -> Quantidade.de(new BigDecimal("1.2345")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("3 casas");
    }

    @Test
    void reconheceQuantidadeInteira() {
        assertThat(Quantidade.ehInteira(new BigDecimal("3.000"))).isTrue();
        assertThat(Quantidade.ehInteira(new BigDecimal("0.000"))).isTrue();
        assertThat(Quantidade.ehInteira(new BigDecimal("1E+2"))).isTrue();
        assertThat(Quantidade.ehInteira(new BigDecimal("3.001"))).isFalse();
    }

    @Test
    void formataComVirgulaEUnidade() {
        assertThat(Quantidade.formatar(new BigDecimal("1.25"), UnidadeMedida.KG)).isEqualTo("1,250 KG");
    }
}
