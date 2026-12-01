package com.estoque.service;

import com.estoque.dto.ClasseAbc;
import com.estoque.dto.ConsumoProduto;
import com.estoque.dto.CurvaAbcItem;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CurvaAbcTest {

    private static ConsumoProduto consumo(long id, String valor) {
        return new ConsumoProduto(id, "SKU" + id, "Produto " + id, new BigDecimal(valor));
    }

    @Test
    void classificaEmAbcPeloPercentualAcumuladoAntesDoItem() {
        // total = 100 -> acumulado: 50, 80, 90, 95, 98, 100
        List<CurvaAbcItem> r = CurvaAbc.calcular(List.of(
                consumo(1, "50"), consumo(2, "30"), consumo(3, "10"),
                consumo(4, "5"), consumo(5, "3"), consumo(6, "2")));

        assertThat(r).extracting(CurvaAbcItem::classe).containsExactly(
                ClasseAbc.A, ClasseAbc.A, ClasseAbc.B, ClasseAbc.B, ClasseAbc.C, ClasseAbc.C);
        assertThat(r.get(0).percentual()).isEqualByComparingTo("50.00");
        assertThat(r.get(1).percentualAcumulado()).isEqualByComparingTo("80.00");
        assertThat(r.get(5).percentualAcumulado()).isEqualByComparingTo("100.00");
    }

    @Test
    void ordenaPorValorDecrescenteMesmoComEntradaDesordenada() {
        List<CurvaAbcItem> r = CurvaAbc.calcular(List.of(consumo(1, "10"), consumo(2, "90")));
        assertThat(r).extracting(CurvaAbcItem::produtoId).containsExactly(2L, 1L);
    }

    @Test
    void itemUnicoQueSozinhoPassaDe80ContinuaNaClasseA() {
        List<CurvaAbcItem> r = CurvaAbc.calcular(List.of(consumo(1, "900"), consumo(2, "100")));
        assertThat(r.get(0).classe()).isEqualTo(ClasseAbc.A);
        assertThat(r.get(1).classe()).isEqualTo(ClasseAbc.B); // começa em 90% (< 95%)
    }

    @Test
    void semConsumoRetornaListaVazia() {
        assertThat(CurvaAbc.calcular(List.of())).isEmpty();
    }
}
