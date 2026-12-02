package com.estoque.service;

import com.estoque.service.VendasPorProduto.ItemVendido;
import com.estoque.util.Rateio;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Rateio do desconto da venda e soma por produto, sem banco. */
class VendasPorProdutoTest {

    private static BigDecimal v(String valor) {
        return new BigDecimal(valor);
    }

    private static ItemVendido item(long venda, String descontoVenda, long produto, String qtd, String total) {
        return new ItemVendido(venda, v(descontoVenda), produto, v(qtd), v(total));
    }

    @Test
    void rateioSomaExatamenteOValorPeloMaiorResto() {
        // 0,10 sobre 10,00 e 7,00: 0,0588 e 0,0411 -> 0,05 + 0,04 e o centavo que falta vai ao maior resto
        assertThat(Rateio.proporcional(v("0.10"), List.of(v("10.00"), v("7.00"))))
                .containsExactly(v("0.06"), v("0.04"));
        // 3 centavos em 6 itens iguais: os 3 primeiros levam (empate fica com quem vem antes)
        assertThat(Rateio.proporcional(v("0.03"), Collections.nCopies(6, v("1.00"))))
                .containsExactly(v("0.01"), v("0.01"), v("0.01"), v("0.00"), v("0.00"), v("0.00"));
        assertThat(Rateio.proporcional(v("0.00"), List.of(v("5.00")))).containsExactly(v("0.00"));
        assertThat(Rateio.proporcional(v("1.00"), List.of(v("0.00")))).containsExactly(v("0.00"));
    }

    @Test
    void somaPorProdutoComODescontoDaVendaRateado() {
        List<ItemVendido> itens = List.of(
                // venda 1: 10,00 + 7,00 com 0,10 de desconto na venda = 16,90
                item(1, "0.10", 100, "1", "10.00"),
                item(1, "0.10", 200, "1", "7.00"),
                // venda 2: sem desconto
                item(2, "0.00", 200, "2.5", "17.50"),
                // venda 3: item único leva o desconto inteiro
                item(3, "1.00", 100, "3", "30.00"));

        Map<Long, VendasPorProduto.Soma> soma = VendasPorProduto.somar(itens);

        assertThat(soma.get(100L).quantidade()).isEqualByComparingTo("4");
        assertThat(soma.get(100L).valor()).isEqualByComparingTo("38.94"); // 9,94 + 29,00
        assertThat(soma.get(200L).quantidade()).isEqualByComparingTo("3.5");
        assertThat(soma.get(200L).valor()).isEqualByComparingTo("24.46"); // 6,96 + 17,50
        // a soma dos produtos é o total das vendas: 16,90 + 17,50 + 29,00
        assertThat(soma.get(100L).valor().add(soma.get(200L).valor())).isEqualByComparingTo("63.40");
    }

    @Test
    void semItensNaoHaProdutos() {
        assertThat(VendasPorProduto.somar(List.of())).isEmpty();
    }
}
