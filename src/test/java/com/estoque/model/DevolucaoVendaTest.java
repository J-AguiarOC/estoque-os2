package com.estoque.model;

import com.estoque.exception.BusinessException;
import com.estoque.model.Venda.NovoItem;
import com.estoque.model.Venda.NovoPagamento;
import com.estoque.model.Venda.NovoReembolso;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Cancelamento, devolução parcial, rateio do desconto e reembolso, sem banco. */
class DevolucaoVendaTest {

    private static final Usuario OPERADOR = new Usuario("op1", "Operador", "hash", Perfil.CAIXA);

    private static Produto produto(String sku, String venda, UnidadeMedida unidade) {
        return new Produto(sku, "Produto " + sku, null, BigDecimal.ONE, new BigDecimal(venda), null, unidade);
    }

    private static BigDecimal v(String valor) {
        return new BigDecimal(valor);
    }

    private static Caixa caixa() {
        return Caixa.abrir(OPERADOR, v("100"));
    }

    private static Venda venda(List<NovoItem> itens, String desconto, NovoPagamento... pagamentos) {
        return Venda.registrar(caixa(), OPERADOR, itens, desconto == null ? null : v(desconto), List.of(pagamentos),
                "chave-12345", "hash");
    }

    private static NovoItem item(Produto p, String qtd) {
        return new NovoItem(p, v(qtd), null, null);
    }

    private static NovoPagamento pag(FormaPagamento forma, String valor) {
        return new NovoPagamento(forma, v(valor));
    }

    private static Map<ItemVenda, BigDecimal> devolver(ItemVenda item, String qtd) {
        Map<ItemVenda, BigDecimal> m = new LinkedHashMap<>();
        m.put(item, v(qtd));
        return m;
    }

    private static BigDecimal soma(Iterable<BigDecimal> valores) {
        BigDecimal s = BigDecimal.ZERO;
        for (BigDecimal x : valores) {
            s = s.add(x);
        }
        return s;
    }

    // ---------- rateio do desconto da venda ----------

    @Test
    void rateioProporcionalDoDescontoDaVenda() {
        Venda venda = venda(List.of(item(produto("A", "30", UnidadeMedida.UN), "1"),
                item(produto("B", "10", UnidadeMedida.UN), "1")), "8", pag(FormaPagamento.PIX, "32"));

        Map<ItemVenda, BigDecimal> liquidos = venda.liquidosPorItem();

        assertThat(liquidos.get(venda.getItens().get(0))).isEqualByComparingTo("24"); // 30 - 6
        assertThat(liquidos.get(venda.getItens().get(1))).isEqualByComparingTo("8");  // 10 - 2
    }

    /** 3 centavos em 6 itens iguais: arredondar cada parte para cima daria 6 centavos e furaria o total. */
    @Test
    void rateioFechaNoCentavoSemDarAUmItemMaisDescontoDoQueEleVale() {
        List<NovoItem> itens = new ArrayList<>();
        for (int k = 1; k <= 6; k++) {
            itens.add(item(produto("P" + k, "5", UnidadeMedida.UN), "1"));
        }
        Venda venda = venda(itens, "0.03", pag(FormaPagamento.PIX, "29.97"));

        Map<ItemVenda, BigDecimal> liquidos = venda.liquidosPorItem();

        assertThat(soma(liquidos.values())).isEqualByComparingTo(venda.getTotal());
        assertThat(liquidos.values()).allSatisfy(l -> assertThat(l).isBetween(v("4.99"), v("5.00")));
        assertThat(liquidos.values().stream().filter(l -> l.compareTo(v("4.99")) == 0)).hasSize(3);
    }

    // ---------- devolução parcial ----------

    @Test
    void devolucaoParcialProporcionalEAUltimaUnidadeLevaOQueFalta() {
        // 3 x 10,00 = 30,00 - 1,00 de desconto na venda = 29,00 (9,666... por unidade)
        Venda venda = venda(List.of(item(produto("A", "10", UnidadeMedida.UN), "3")), "1",
                pag(FormaPagamento.PIX, "29"));
        ItemVenda a = venda.getItens().get(0);

        Devolucao d1 = venda.devolver(devolver(a, "1"), "Defeito", "admin", caixa(), null);
        Devolucao d2 = venda.devolver(devolver(a, "1"), "Defeito", "admin", caixa(), null);
        Devolucao d3 = venda.devolver(devolver(a, "1"), "Defeito", "admin", caixa(), null);

        assertThat(d1.getValor()).isEqualByComparingTo("9.67");
        assertThat(d2.getValor()).isEqualByComparingTo("9.67");
        assertThat(d3.getValor()).isEqualByComparingTo("9.66");
        assertThat(venda.getValorDevolvido()).isEqualByComparingTo("29.00");
        assertThat(a.getQuantidadeDevolvida()).isEqualByComparingTo("3");
        assertThat(a.restante()).isEqualByComparingTo("0");
        assertThat(venda.getStatus()).isEqualTo(StatusVenda.CONCLUIDA); // devolução não cancela
        assertThat(venda.getDevolucoes()).hasSize(3);
    }

    @Test
    void devolucaoRegistraTipoMotivoQuemFezEReembolsoNaFormaUnica() {
        Venda venda = venda(List.of(item(produto("A", "10", UnidadeMedida.UN), "2")), null,
                pag(FormaPagamento.DEBITO, "20"));

        Devolucao d = venda.devolver(devolver(venda.getItens().get(0), "1"), "  Cliente desistiu ", "admin",
                caixa(), null);

        assertThat(d.getTipo()).isEqualTo(TipoDevolucao.DEVOLUCAO);
        assertThat(d.getMotivo()).isEqualTo("Cliente desistiu");
        assertThat(d.getUsuarioLogin()).isEqualTo("admin");
        assertThat(d.getItens()).hasSize(1);
        assertThat(d.getReembolsos()).hasSize(1);
        assertThat(d.getReembolsos().get(0).getForma()).isEqualTo(FormaPagamento.DEBITO);
        assertThat(d.getReembolsos().get(0).getValor()).isEqualByComparingTo("10");
    }

    @Test
    void devolucaoFracionadaRespeitaAUnidade() {
        Produto fio = produto("FIO", "40", UnidadeMedida.KG);
        Produto parafuso = produto("PAR", "1", UnidadeMedida.UN);
        Venda venda = venda(List.of(item(fio, "1.5"), item(parafuso, "10")), null, pag(FormaPagamento.PIX, "70"));

        Devolucao d = venda.devolver(devolver(venda.getItens().get(0), "0.250"), "Sobrou", "admin", caixa(), null);

        assertThat(d.getValor()).isEqualByComparingTo("10.00");
        assertThatThrownBy(() -> venda.devolver(devolver(venda.getItens().get(1), "0.5"), "x", "admin", caixa(), null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("só aceita quantidade inteira");
    }

    @Test
    void naoDevolveMaisDoQueResta() {
        Venda venda = venda(List.of(item(produto("A", "10", UnidadeMedida.UN), "2")), null,
                pag(FormaPagamento.PIX, "20"));
        ItemVenda a = venda.getItens().get(0);
        venda.devolver(devolver(a, "1"), "Defeito", "admin", caixa(), null);

        assertThatThrownBy(() -> venda.devolver(devolver(a, "2"), "Defeito", "admin", caixa(), null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("maior que o que resta para devolver (1,000 UN)");
        assertThat(a.getQuantidadeDevolvida()).isEqualByComparingTo("1");
        assertThat(venda.getDevolucoes()).hasSize(1);
    }

    // ---------- cancelamento ----------

    @Test
    void cancelamentoDevolveTudoEEspelhaOsPagamentos() {
        // 30,00: PIX 20 + dinheiro 10 (cliente entregou 50, troco 40)
        Venda venda = venda(List.of(item(produto("A", "10", UnidadeMedida.UN), "3")), null,
                pag(FormaPagamento.PIX, "20"), pag(FormaPagamento.DINHEIRO, "50"));

        Devolucao d = venda.cancelar("Erro de digitação", "admin", caixa(), null);

        assertThat(venda.getStatus()).isEqualTo(StatusVenda.CANCELADA);
        assertThat(d.getTipo()).isEqualTo(TipoDevolucao.CANCELAMENTO);
        assertThat(d.getValor()).isEqualByComparingTo("30");
        assertThat(d.reembolsadoEm(FormaPagamento.PIX)).isEqualByComparingTo("20");
        assertThat(d.reembolsadoEm(FormaPagamento.DINHEIRO)).isEqualByComparingTo("10"); // o troco não volta
        assertThat(venda.getItens().get(0).restante()).isEqualByComparingTo("0");
    }

    @Test
    void cancelamentoDepoisDeDevolucaoDevolveSoORestoESomaOTotal() {
        Produto a = produto("A", "10", UnidadeMedida.UN);
        Produto b = produto("B", "10", UnidadeMedida.UN);
        Venda venda = venda(List.of(item(a, "2"), item(b, "1")), null,
                pag(FormaPagamento.PIX, "20"), pag(FormaPagamento.DINHEIRO, "10"));
        venda.devolver(devolver(venda.getItens().get(1), "1"), "Defeito", "admin", caixa(),
                List.of(new NovoReembolso(FormaPagamento.PIX, v("10"))));

        Devolucao d = venda.cancelar("Cliente desistiu", "admin", caixa(), null);

        assertThat(d.getItens()).hasSize(1); // só o item A ainda tinha o que devolver
        assertThat(d.getValor()).isEqualByComparingTo("20");
        assertThat(d.reembolsadoEm(FormaPagamento.PIX)).isEqualByComparingTo("10");
        assertThat(d.reembolsadoEm(FormaPagamento.DINHEIRO)).isEqualByComparingTo("10");
        assertThat(venda.getValorDevolvido()).isEqualByComparingTo(venda.getTotal());
    }

    @Test
    void vendaCanceladaNaoAceitaDevolucaoNemNovoCancelamento() {
        Venda venda = venda(List.of(item(produto("A", "10", UnidadeMedida.UN), "2")), null,
                pag(FormaPagamento.PIX, "20"));
        venda.cancelar("Erro", "admin", caixa(), null);

        assertThatThrownBy(() -> venda.cancelar("De novo", "admin", caixa(), null))
                .isInstanceOf(BusinessException.class).hasMessageContaining("CANCELADA");
        assertThatThrownBy(() -> venda.devolver(devolver(venda.getItens().get(0), "1"), "x", "admin", caixa(), null))
                .isInstanceOf(BusinessException.class).hasMessageContaining("CANCELADA");
    }

    @Test
    void naoCancelaVendaComTudoJaDevolvido() {
        Venda venda = venda(List.of(item(produto("A", "10", UnidadeMedida.UN), "1")), null,
                pag(FormaPagamento.PIX, "10"));
        venda.devolver(devolver(venda.getItens().get(0), "1"), "Defeito", "admin", caixa(), null);

        assertThatThrownBy(() -> venda.cancelar("Erro", "admin", caixa(), null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("já foram devolvidos");
    }

    // ---------- motivo, caixa e reembolso ----------

    @Test
    void motivoEhObrigatorio() {
        Venda venda = venda(List.of(item(produto("A", "10", UnidadeMedida.UN), "1")), null,
                pag(FormaPagamento.PIX, "10"));

        assertThatThrownBy(() -> venda.cancelar("  ", "admin", caixa(), null))
                .isInstanceOf(BusinessException.class).hasMessageContaining("motivo");
        assertThat(venda.getStatus()).isEqualTo(StatusVenda.CONCLUIDA);
    }

    @Test
    void reembolsoPrecisaDeCaixaAberto() {
        Venda venda = venda(List.of(item(produto("A", "10", UnidadeMedida.UN), "1")), null,
                pag(FormaPagamento.PIX, "10"));
        Caixa fechado = caixa();
        fechado.fechar(Map.of(), Map.of(), "op1", null);

        assertThatThrownBy(() -> venda.cancelar("Erro", "admin", fechado, null))
                .isInstanceOf(BusinessException.class).hasMessageContaining("fechado");
        assertThat(venda.getStatus()).isEqualTo(StatusVenda.CONCLUIDA);
    }

    @Test
    void vendaComPagamentoMistoExigeInformarOReembolsoDaDevolucao() {
        Venda venda = venda(List.of(item(produto("A", "10", UnidadeMedida.UN), "3")), null,
                pag(FormaPagamento.PIX, "20"), pag(FormaPagamento.DINHEIRO, "10"));
        ItemVenda a = venda.getItens().get(0);

        assertThatThrownBy(() -> venda.devolver(devolver(a, "1"), "Defeito", "admin", caixa(), null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Informe como o valor de R$ 10,00 volta ao cliente");
        assertThat(a.getQuantidadeDevolvida()).isEqualByComparingTo("0"); // nada pela metade
    }

    @Test
    void reembolsosPrecisamFecharComOValorENaoPassarDoPagoNaForma() {
        Venda venda = venda(List.of(item(produto("A", "10", UnidadeMedida.UN), "3")), null,
                pag(FormaPagamento.PIX, "20"), pag(FormaPagamento.DINHEIRO, "10"));
        ItemVenda a = venda.getItens().get(0);

        assertThatThrownBy(() -> venda.devolver(devolver(a, "1"), "Defeito", "admin", caixa(),
                List.of(new NovoReembolso(FormaPagamento.PIX, v("9.99")))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("somam R$ 9,99, mas o valor devolvido é R$ 10,00");
        assertThatThrownBy(() -> venda.devolver(devolver(a, "2"), "Defeito", "admin", caixa(),
                List.of(new NovoReembolso(FormaPagamento.DINHEIRO, v("20")))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Reembolso em DINHEIRO (R$ 20,00) maior que o pago nessa forma");
        assertThatThrownBy(() -> venda.devolver(devolver(a, "1"), "Defeito", "admin", caixa(),
                List.of(new NovoReembolso(FormaPagamento.CREDITO, v("10")))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("CREDITO");

        Devolucao ok = venda.devolver(devolver(a, "2"), "Defeito", "admin", caixa(), List.of(
                new NovoReembolso(FormaPagamento.PIX, v("15")), new NovoReembolso(FormaPagamento.DINHEIRO, v("5"))));
        assertThat(ok.reembolsadoEm(FormaPagamento.PIX)).isEqualByComparingTo("15");
        assertThat(ok.reembolsadoEm(FormaPagamento.DINHEIRO)).isEqualByComparingTo("5");
    }
}
