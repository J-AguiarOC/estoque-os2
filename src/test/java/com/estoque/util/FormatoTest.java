package com.estoque.util;

import com.estoque.model.UnidadeMedida;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/** Números nas mensagens para pessoas, em pt-BR (pendência da etapa 7: "5000.00", "500,000 UN"). */
class FormatoTest {

    @Test
    void reaisComMilharEDuasCasas() {
        assertThat(Formato.reais(new BigDecimal("5000"))).isEqualTo("R$ 5.000,00");
        assertThat(Formato.reais(new BigDecimal("0.5"))).isEqualTo("R$ 0,50");
        assertThat(Formato.reais(new BigDecimal("-3.00"))).isEqualTo("-R$ 3,00");
    }

    @Test
    void quantidadeSemZerosASobraComUnidade() {
        assertThat(Formato.quantidade(new BigDecimal("500.000"), UnidadeMedida.UN)).isEqualTo("500 UN");
        assertThat(Formato.quantidade(new BigDecimal("1.250"), UnidadeMedida.KG)).isEqualTo("1,25 KG");
        assertThat(Formato.quantidade(new BigDecimal("1234.5"), UnidadeMedida.M)).isEqualTo("1.234,5 M");
    }

    @Test
    void percentualSemZerosASobra() {
        assertThat(Formato.percentual(new BigDecimal("12.50"))).isEqualTo("12,5%");
        assertThat(Formato.percentual(new BigDecimal("10.00"))).isEqualTo("10%");
    }
}
