package com.estoque.model;

import com.estoque.exception.BusinessException;
import com.estoque.model.Venda.NovoItem;
import com.estoque.model.Venda.NovoPagamento;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Regras de valor da venda, sem banco: subtotal, descontos, total, pagamentos e troco. */
class VendaTest {

    private static final Usuario OPERADOR = new Usuario("op1", "Operador", "hash", Perfil.CAIXA);
    private static final Produto PARAFUSO = produto("PAR-1", "25.00", UnidadeMedida.UN);
    private static final Produto FIO = produto("FIO-1", "40.00", UnidadeMedida.KG);

    private static Produto produto(String sku, String venda, UnidadeMedida unidade) {
        return new Produto(sku, "Produto " + sku, null, new BigDecimal("1"), new BigDecimal(venda), null, unidade);
    }

    private static BigDecimal v(String valor) {
        return new BigDecimal(valor);
    }

    private static Caixa caixaAberto() {
        return Caixa.abrir(OPERADOR, v("100"));
    }

    private static NovoItem item(Produto p, String qtd) {
        return new NovoItem(p, v(qtd), null, null);
    }

    private static NovoPagamento pag(FormaPagamento forma, String valor) {
        return new NovoPagamento(forma, v(valor));
    }

    private static Venda venda(List<NovoItem> itens, String desconto, List<NovoPagamento> pagamentos) {
        return Venda.registrar(caixaAberto(), OPERADOR, itens, desconto == null ? null : v(desconto), pagamentos,
                "chave-12345", "hash");
    }

    @Test
    void calculaSubtotaisDescontosETotalEGravaOsPrecosDoMomento() {
        Venda venda = venda(List.of(
                        new NovoItem(PARAFUSO, v("2"), null, v("5")),   // 50,00 - 5,00
                        new NovoItem(FIO, v("1.250"), null, null)),   // 1,250 x 40,00 = 50,00
                "10", List.of(pag(FormaPagamento.PIX, "85")));

        assertThat(venda.getSubtotal()).isEqualTo(v("100.00"));
        assertThat(venda.getDescontoItens()).isEqualTo(v("5.00"));
        assertThat(venda.getDescontoVenda()).isEqualTo(v("10.00"));
        assertThat(venda.getTotal()).isEqualTo(v("85.00"));
        assertThat(venda.getTroco()).isEqualByComparingTo("0");
        assertThat(venda.getStatus()).isEqualTo(StatusVenda.CONCLUIDA);

        ItemVenda parafuso = venda.getItens().get(0);
        assertThat(parafuso.getSku()).isEqualTo("PAR-1");
        assertThat(parafuso.getPrecoTabela()).isEqualTo(v("25.00"));
        assertThat(parafuso.getPrecoUnitario()).isEqualTo(v("25.00"));
        assertThat(parafuso.getSubtotal()).isEqualTo(v("50.00"));
        assertThat(parafuso.getTotal()).isEqualTo(v("45.00"));
        assertThat(parafuso.precoAlterado()).isFalse();
        assertThat(venda.getItens().get(1).getQuantidade()).isEqualTo(v("1.250"));
        assertThat(venda.getItens().get(1).getUnidade()).isEqualTo(UnidadeMedida.KG);
    }

    @Test
    void precoInformadoDiferenteDoCadastroFicaMarcadoComoAlterado() {
        Venda venda = venda(List.of(new NovoItem(PARAFUSO, v("1"), v("20"), null)), null,
                List.of(pag(FormaPagamento.DEBITO, "20")));

        ItemVenda item = venda.getItens().get(0);
        assertThat(item.getPrecoTabela()).isEqualTo(v("25.00"));
        assertThat(item.getPrecoUnitario()).isEqualTo(v("20.00"));
        assertThat(item.precoAlterado()).isTrue();
    }

    @Test
    void pagamentoMistoComTrocoSoNoDinheiro() {
        // total 100: 30 no PIX, 50 no débito, cliente entrega 50 em dinheiro -> aplicado 20, troco 30
        Venda venda = venda(List.of(item(PARAFUSO, "4")), null, List.of(
                pag(FormaPagamento.PIX, "30"), pag(FormaPagamento.DEBITO, "50"), pag(FormaPagamento.DINHEIRO, "50")));

        assertThat(venda.getTroco()).isEqualTo(v("30.00"));
        Map<FormaPagamento, Pagamento> porForma = new EnumMap<>(FormaPagamento.class);
        venda.getPagamentos().forEach(p -> porForma.put(p.getForma(), p));
        assertThat(porForma.get(FormaPagamento.DINHEIRO).getValor()).isEqualTo(v("20.00"));
        assertThat(porForma.get(FormaPagamento.DINHEIRO).getValorRecebido()).isEqualTo(v("50.00"));
        assertThat(porForma.get(FormaPagamento.PIX).getValor()).isEqualTo(v("30.00"));
        assertThat(porForma.get(FormaPagamento.DEBITO).getValorRecebido()).isEqualTo(v("50.00"));
    }

    @Test
    void pagamentoInsuficienteEhRecusado() {
        assertThatThrownBy(() -> venda(List.of(item(PARAFUSO, "4")), null,
                List.of(pag(FormaPagamento.PIX, "60"), pag(FormaPagamento.DINHEIRO, "39.99"))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Pagamento insuficiente")
                .hasMessageContaining("faltam R$ 0,01");
    }

    @Test
    void pixOuCartaoNaoPassamDoTotal() {
        assertThatThrownBy(() -> venda(List.of(item(PARAFUSO, "1")), null,
                List.of(pag(FormaPagamento.CREDITO, "30"))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("troco só em dinheiro");
    }

    @Test
    void dinheiroDesnecessarioEhRecusado() {
        assertThatThrownBy(() -> venda(List.of(item(PARAFUSO, "1")), null,
                List.of(pag(FormaPagamento.PIX, "25"), pag(FormaPagamento.DINHEIRO, "10"))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("já cobrem o total");
    }

    @Test
    void descontoDoItemNaoPassaDoValorDoItem() {
        assertThatThrownBy(() -> venda(List.of(new NovoItem(PARAFUSO, v("1"), null, v("25.01"))), null,
                List.of(pag(FormaPagamento.PIX, "1"))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("maior que o valor do item");
    }

    @Test
    void descontoDaVendaNaoPassaDoValorDosItensNemZeraOTotal() {
        assertThatThrownBy(() -> venda(List.of(item(PARAFUSO, "1")), "25.01", List.of(pag(FormaPagamento.PIX, "1"))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("maior que o valor dos itens");
        assertThatThrownBy(() -> venda(List.of(item(PARAFUSO, "1")), "25", List.of(pag(FormaPagamento.PIX, "1"))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("maior que zero");
    }

    /** #40: o total cabe em NUMERIC(14,2); acima disso, 422 em vez de estourar a coluna (409 genérico). */
    @Test
    void totalAcimaDoQueOBancoGuardaEhRecusado() {
        Produto caro = produto("CARO-1", "9999999999.99", UnidadeMedida.UN);
        assertThatThrownBy(() -> venda(List.of(item(caro, "101")), null, List.of(pag(FormaPagamento.PIX, "1"))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("máximo");
        assertThatThrownBy(() -> venda(List.of(item(caro, "60"), item(caro, "41")), null,
                List.of(pag(FormaPagamento.PIX, "1"))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("máximo");
        Venda limite = venda(List.of(item(caro, "100")), null, List.of(pag(FormaPagamento.PIX, "999999999999.00")));
        assertThat(limite.getTotal()).isEqualByComparingTo("999999999999.00");
    }

    @Test
    void quantidadeSegueAUnidadeDoProduto() {
        assertThatThrownBy(() -> venda(List.of(item(PARAFUSO, "1.5")), null, List.of(pag(FormaPagamento.PIX, "50"))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("só aceita quantidade inteira");
    }

    @Test
    void produtoInativoNaoEntraNaVenda() {
        Produto inativo = produto("INA-1", "10", UnidadeMedida.UN);
        inativo.inativar();

        assertThatThrownBy(() -> venda(List.of(item(inativo, "1")), null, List.of(pag(FormaPagamento.PIX, "10"))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("inativo");
    }

    @Test
    void naoVendeEmCaixaFechado() {
        Caixa caixa = caixaAberto();
        caixa.fechar(Map.of(), Map.of(), "op1", null);

        assertThatThrownBy(() -> Venda.registrar(caixa, OPERADOR, List.of(item(PARAFUSO, "1")), null,
                List.of(pag(FormaPagamento.PIX, "25")), "chave-12345", "hash"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("fechado");
    }

    @Test
    void limiteDeDescontoComparadoSemArredondar() {
        // bruto 100, desconto 10: exatamente 10% não excede; 10,01 excede
        Venda dez = venda(List.of(item(PARAFUSO, "4")), "10", List.of(pag(FormaPagamento.PIX, "90")));
        Venda dezEUmCentavo = venda(List.of(item(PARAFUSO, "4")), "10.01", List.of(pag(FormaPagamento.PIX, "89.99")));

        assertThat(dez.percentualDesconto()).isEqualByComparingTo("10");
        assertThat(dez.descontoExcede(v("10"))).isFalse();
        assertThat(dezEUmCentavo.descontoExcede(v("10"))).isTrue();
    }

    @Test
    void numeroEhAtribuidoUmaVezSo() {
        Venda venda = venda(List.of(item(PARAFUSO, "1")), null, List.of(pag(FormaPagamento.PIX, "25")));

        venda.numerar(7);

        assertThat(venda.getNumero()).isEqualTo(7);
        assertThatThrownBy(() -> venda.numerar(8)).isInstanceOf(IllegalStateException.class);
    }
}
