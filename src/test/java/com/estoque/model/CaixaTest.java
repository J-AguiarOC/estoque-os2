package com.estoque.model;

import com.estoque.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Regras do caixa sem banco: fundo, sangria, suprimento e conferência do fechamento. */
class CaixaTest {

    private static final Usuario OPERADOR = new Usuario("op1", "Operador", "hash", Perfil.CAIXA);
    private static final Map<FormaPagamento, BigDecimal> SEM_VENDAS = Map.of();

    private static BigDecimal v(String valor) {
        return new BigDecimal(valor);
    }

    private static Caixa caixa(String fundo) {
        return Caixa.abrir(OPERADOR, v(fundo));
    }

    private static ConferenciaCaixa conferencia(Caixa c, FormaPagamento forma) {
        return c.getConferencias().stream().filter(x -> x.getFormaPagamento() == forma).findFirst().orElseThrow();
    }

    @Test
    void abreComFundoDeTrocoEmDuasCasas() {
        Caixa c = caixa("150");

        assertThat(c.isAberto()).isTrue();
        assertThat(c.getStatus()).isEqualTo(StatusCaixa.ABERTO);
        assertThat(c.getFundoTroco()).isEqualTo(v("150.00"));
        assertThat(c.getOperador()).isSameAs(OPERADOR);
    }

    @Test
    void fundoDeTrocoZeroEhPermitidoMasNegativoNao() {
        assertThat(caixa("0").getFundoTroco()).isEqualByComparingTo("0");
        assertThatThrownBy(() -> caixa("-0.01"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("fundo de troco");
    }

    @Test
    void sangriaESuprimentoExigemMotivo() {
        Caixa c = caixa("100");

        assertThatThrownBy(() -> c.suprimento(v("10"), " ", "op1"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("motivo");
        assertThatThrownBy(() -> c.sangria(v("10"), null, "op1", BigDecimal.ZERO))
                .isInstanceOf(BusinessException.class).hasMessageContaining("motivo");
        assertThat(c.getMovimentos()).isEmpty();
    }

    @Test
    void valorDoMovimentoPrecisaSerPositivo() {
        Caixa c = caixa("100");

        assertThatThrownBy(() -> c.suprimento(v("0"), "Troco", "op1"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("maior que zero");
        assertThatThrownBy(() -> c.sangria(v("-5"), "Cofre", "op1", BigDecimal.ZERO))
                .isInstanceOf(BusinessException.class).hasMessageContaining("maior que zero");
    }

    @Test
    void movimentoGuardaTipoValorMotivoEQuemFez() {
        Caixa c = caixa("100");

        MovimentoCaixa m = c.suprimento(v("25.5"), "  Reforço de troco ", "admin");

        assertThat(m.getTipo()).isEqualTo(TipoMovimentoCaixa.SUPRIMENTO);
        assertThat(m.getValor()).isEqualTo(v("25.50"));
        assertThat(m.getMotivo()).isEqualTo("Reforço de troco");
        assertThat(m.getUsuarioLogin()).isEqualTo("admin");
        assertThat(m.getDataHora()).isNotNull();
    }

    /** Dinheiro em caixa = fundo + suprimentos - sangrias + vendas em dinheiro. */
    @Test
    void sangriaNaoPassaDoDinheiroEmCaixa() {
        Caixa c = caixa("100");
        c.suprimento(v("50"), "Troco", "op1");

        assertThatThrownBy(() -> c.sangria(v("150.01"), "Cofre", "op1", BigDecimal.ZERO))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("maior que o dinheiro em caixa");

        c.sangria(v("150"), "Cofre", "op1", BigDecimal.ZERO); // exatamente o que há: permitido
        assertThat(c.dinheiroEsperado(BigDecimal.ZERO)).isEqualByComparingTo("0");
    }

    @Test
    void sangriaContaAsVendasEmDinheiro() {
        Caixa c = caixa("100");

        c.sangria(v("250"), "Cofre", "op1", v("200"));

        assertThat(c.dinheiroEsperado(v("200"))).isEqualByComparingTo("50");
    }

    @Test
    void fechamentoConfereCadaFormaERegistraADiferenca() {
        Caixa c = caixa("100");
        c.suprimento(v("50"), "Troco", "op1");
        c.sangria(v("30"), "Cofre", "op1", BigDecimal.ZERO);
        Map<FormaPagamento, BigDecimal> vendas = Map.of(
                FormaPagamento.DINHEIRO, v("200"), FormaPagamento.PIX, v("80"), FormaPagamento.DEBITO, v("40"));

        // falta 5 no dinheiro, PIX e débito batem, crédito não informado (= 0) e sem vendas
        c.fechar(Map.of(FormaPagamento.DINHEIRO, v("315"), FormaPagamento.PIX, v("80"),
                FormaPagamento.DEBITO, v("40")), vendas, "op1", "  Faltou troco ");

        assertThat(c.getStatus()).isEqualTo(StatusCaixa.FECHADO);
        assertThat(c.getConferencias()).hasSize(FormaPagamento.values().length);

        ConferenciaCaixa dinheiro = conferencia(c, FormaPagamento.DINHEIRO);
        assertThat(dinheiro.getValorEsperado()).isEqualByComparingTo("320"); // 100 + 50 - 30 + 200
        assertThat(dinheiro.getValorContado()).isEqualByComparingTo("315");
        assertThat(dinheiro.getDiferenca()).isEqualByComparingTo("-5");

        assertThat(conferencia(c, FormaPagamento.PIX).getDiferenca()).isEqualByComparingTo("0");
        ConferenciaCaixa credito = conferencia(c, FormaPagamento.CREDITO);
        assertThat(credito.getValorEsperado()).isEqualByComparingTo("0");
        assertThat(credito.getValorContado()).isEqualByComparingTo("0");

        assertThat(c.getTotalEsperado()).isEqualTo(v("440.00"));
        assertThat(c.getTotalContado()).isEqualTo(v("435.00"));
        assertThat(c.getDiferenca()).isEqualTo(v("-5.00"));
        assertThat(c.getFechadoPor()).isEqualTo("op1");
        assertThat(c.getObservacaoFechamento()).isEqualTo("Faltou troco");
        assertThat(c.getDataFechamento()).isNotNull();
    }

    @Test
    void sobraNoFechamentoEhDiferencaPositiva() {
        Caixa c = caixa("100");

        c.fechar(Map.of(FormaPagamento.DINHEIRO, v("102.50")), SEM_VENDAS, "op1", null);

        assertThat(conferencia(c, FormaPagamento.DINHEIRO).getDiferenca()).isEqualByComparingTo("2.50");
        assertThat(c.getDiferenca()).isEqualByComparingTo("2.50");
        assertThat(c.getObservacaoFechamento()).isNull();
    }

    @Test
    void dinheiroContadoNegativoEhRecusado() {
        Caixa c = caixa("100");

        assertThatThrownBy(() -> c.fechar(Map.of(FormaPagamento.DINHEIRO, v("-1")), SEM_VENDAS, "op1", null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("DINHEIRO");
        assertThat(c.isAberto()).isTrue();
    }

    /** Auditoria #39: estorno em PIX de venda de outro caixa; o extrato do dia mostra -50 e confere. */
    @Test
    void formaQueNaoEhDinheiroAceitaContadoNegativoDoEstorno() {
        Caixa c = caixa("0");

        c.fechar(Map.of(FormaPagamento.PIX, v("-50")), Map.of(FormaPagamento.PIX, v("-50")), "op1", null);

        ConferenciaCaixa pix = conferencia(c, FormaPagamento.PIX);
        assertThat(pix.getValorEsperado()).isEqualByComparingTo("-50");
        assertThat(pix.getValorContado()).isEqualByComparingTo("-50");
        assertThat(c.getDiferenca()).isEqualByComparingTo("0");
    }

    @Test
    void caixaFechadoEhImutavel() {
        Caixa c = caixa("100");
        c.fechar(Map.of(FormaPagamento.DINHEIRO, v("100")), SEM_VENDAS, "op1", null);

        assertThatThrownBy(() -> c.suprimento(v("10"), "Troco", "op1"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("fechado");
        assertThatThrownBy(() -> c.sangria(v("10"), "Cofre", "op1", BigDecimal.ZERO))
                .isInstanceOf(BusinessException.class).hasMessageContaining("fechado");
        assertThatThrownBy(() -> c.fechar(Map.of(), SEM_VENDAS, "op1", null))
                .isInstanceOf(BusinessException.class).hasMessageContaining("fechado");
        assertThat(c.getConferencias()).hasSize(FormaPagamento.values().length);
    }
}
