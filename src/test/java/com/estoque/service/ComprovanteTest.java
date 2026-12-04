package com.estoque.service;

import com.estoque.dto.RelatorioVendas;
import com.estoque.dto.VendaResponse;
import com.estoque.model.FormaPagamento;
import com.estoque.model.StatusVenda;
import com.estoque.model.UnidadeMedida;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/** Cupom de 80 mm: frase "Sem valor fiscal", escape de HTML e altura da página, sem banco. */
class ComprovanteTest {

    private static final Pattern PAGINA = Pattern.compile("@page \\{ size: 80mm (\\d+)mm; margin: 0; }");

    private static BigDecimal v(String valor) {
        return new BigDecimal(valor);
    }

    private static VendaResponse.Item item(String sku, String nome, String qtd, String preco) {
        BigDecimal subtotal = v(preco).multiply(v(qtd)).setScale(2);
        return new VendaResponse.Item(1L, sku, nome, UnidadeMedida.UN, v(qtd), v(preco), v(preco), subtotal,
                v("0.00"), subtotal, v("0.000"), v("0.00"));
    }

    private static VendaResponse venda(StatusVenda status, List<VendaResponse.Item> itens) {
        return venda(status, itens, null);
    }

    private static VendaResponse venda(StatusVenda status, List<VendaResponse.Item> itens, String cliente) {
        BigDecimal total = itens.stream().map(VendaResponse.Item::total).reduce(v("0.00"), BigDecimal::add);
        return new VendaResponse(10L, 7L, 1L, "caixa1", cliente == null ? null : 3L, cliente, status,
                LocalDateTime.of(2026, 12, 2, 14, 30),
                total, v("0.00"), v("0.00"), total, v("0.00"), v("0.00"), itens,
                List.of(new VendaResponse.PagamentoFeito(FormaPagamento.PIX, total, total)), List.of());
    }

    private static int alturaMm(String html) {
        Matcher m = PAGINA.matcher(html);
        assertThat(m.find()).as("@page com 80 mm de largura e altura calculada").isTrue();
        return Integer.parseInt(m.group(1));
    }

    @Test
    void trazSemValorFiscalNoCabecalhoENoRodape() {
        String html = Comprovante.html(venda(StatusVenda.CONCLUIDA, List.of(item("PAR-1", "Parafuso", "2", "1.50"))));
        assertThat(html.indexOf(Cupom.SEM_VALOR_FISCAL)).isPositive();
        assertThat(html.lastIndexOf(Cupom.SEM_VALOR_FISCAL)).isGreaterThan(html.indexOf("TOTAL"));
        assertThat(html).contains("não substitui a nota fiscal")
                .contains("Venda nº 7").contains("02/12/2026 14:30").contains("R$ 3,00").contains("Pix")
                .doesNotContain("VENDA CANCELADA")
                .doesNotContain("<script");
    }

    @Test
    void escapaTextoDoCadastro() {
        String html = Comprovante.html(venda(StatusVenda.CANCELADA,
                List.of(item("X\"1", "<img src=x onerror=alert(1)>", "1", "5.00"))));
        assertThat(html).doesNotContain("<img").contains("&lt;img src=x onerror=alert(1)&gt;")
                .contains("X&quot;1").contains("VENDA CANCELADA");
    }

    @Test
    void nomeDoClienteSaiEscapado() {
        String html = Comprovante.html(venda(StatusVenda.CONCLUIDA, List.of(item("A", "Arruela", "1", "1.00")),
                "Ana <b>&</b>"));
        assertThat(html).contains("Cliente: Ana &lt;b&gt;&amp;&lt;/b&gt;").doesNotContain("<b>");
    }

    @Test
    void alturaDaPaginaCresceComOsItens() {
        int um = alturaMm(Comprovante.html(venda(StatusVenda.CONCLUIDA, List.of(item("A", "Arruela", "1", "1.00")))));
        List<VendaResponse.Item> muitos = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            muitos.add(item("SKU-" + i, "Produto " + i, "1", "1.00"));
        }
        int trinta = alturaMm(Comprovante.html(venda(StatusVenda.CONCLUIDA, muitos)));
        // cupom curto não gasta papel de folha inteira; cada item a mais (nome + quantidade) soma ~9 mm
        assertThat(um).isBetween(80, 160);
        assertThat(trinta - um).isBetween(29 * 8, 29 * 11);
    }

    @Test
    void nomeLongoQuebraEmMaisLinhas() {
        assertThat(Cupom.linhas("x".repeat(Cupom.COLUNAS), Cupom.COLUNAS)).isEqualTo(1);
        assertThat(Cupom.linhas("x".repeat(Cupom.COLUNAS + 1), Cupom.COLUNAS)).isEqualTo(2);
        assertThat(Cupom.linhas("", Cupom.COLUNAS)).isEqualTo(1);
        int curto = new Cupom().item("Parafuso").alturaMm();
        int longo = new Cupom().item("Parafuso sextavado zincado 1/4 x 2 pol. com porca e arruela lisa").alturaMm();
        assertThat(longo).isGreaterThan(curto);
    }

    /**
     * Não é teste automático: grava cupons de exemplo para conferir a impressão num navegador real
     * ({@code mvn test -Dtest=ComprovanteTest -Dcupom.saida=C:/pasta}). Ver PROGRESSO.md, etapa 6.
     */
    @Test
    @EnabledIfSystemProperty(named = "cupom.saida", matches = ".+")
    void gravarExemplos() throws Exception {
        Path pasta = Path.of(System.getProperty("cupom.saida"));
        Files.createDirectories(pasta);
        List<VendaResponse.Item> itens = new ArrayList<>();
        for (int i = 1; i <= 25; i++) {
            String nome = i % 5 == 0 ? "Parafuso sextavado zincado 1/4 x 2 pol. com porca e arruela lisa" : "Produto " + i;
            itens.add(item("SKU-" + i, nome, String.valueOf(i), "1.99"));
        }
        Files.writeString(pasta.resolve("venda-1-item.html"),
                Comprovante.html(venda(StatusVenda.CONCLUIDA, itens.subList(0, 1))), StandardCharsets.UTF_8);
        Files.writeString(pasta.resolve("venda-25-itens.html"),
                Comprovante.html(venda(StatusVenda.CANCELADA, itens)), StandardCharsets.UTF_8);
        Files.writeString(pasta.resolve("fechamento.html"), ComprovanteFechamento.html(fechamento()),
                StandardCharsets.UTF_8);
    }

    private static RelatorioVendas.Caixa fechamento() {
        List<RelatorioVendas.FormaCaixa> formas = List.of(
                new RelatorioVendas.FormaCaixa(FormaPagamento.DINHEIRO, v("65.00"), v("10.00"), v("135.00"), v("130.00"), v("-5.00")),
                new RelatorioVendas.FormaCaixa(FormaPagamento.PIX, v("6.50"), v("0.00"), v("6.50"), v("6.50"), v("0.00")),
                new RelatorioVendas.FormaCaixa(FormaPagamento.DEBITO, v("10.00"), v("10.00"), v("0.00"), v("0.00"), v("0.00")),
                new RelatorioVendas.FormaCaixa(FormaPagamento.CREDITO, v("32.00"), v("0.00"), v("32.00"), v("34.00"), v("2.00")));
        return new RelatorioVendas.Caixa(3L, "caixa1", LocalDateTime.of(2026, 12, 2, 8, 0),
                LocalDateTime.of(2026, 12, 2, 18, 5), "admin", "Nota de <5> sumiu", 5, 2, v("150.00"), v("50.00"),
                v("120.00"), formas, v("173.50"), v("170.50"), v("-3.00"));
    }

    @Test
    void fechamentoMostraDeOndeVemOEsperadoEADiferencaPorExtenso() {
        String html = ComprovanteFechamento.html(fechamento());
        assertThat(html).contains("FECHAMENTO DE CAIXA").contains(Cupom.SEM_VALOR_FISCAL)
                .contains("Caixa nº 3").contains("Fundo de troco").contains("R$ 150,00")
                .contains("- Sangrias").contains("R$ 120,00").contains("= Esperado").contains("R$ 135,00")
                .contains("falta R$ 5,00").contains("sobra R$ 2,00").contains("falta R$ 3,00")
                .contains("Nota de &lt;5&gt; sumiu").contains("Conferido por");
        assertThat(ComprovanteFechamento.diferenca(v("0.00"))).isEqualTo("confere");
        alturaMm(html);
    }

    /** #61: observação e nomes vêm do usuário; nada vira HTML no comprovante de fechamento. */
    @Test
    void fechamentoEscapaObservacaoEOperador() {
        String ataque = "<img src=x onerror=alert(1)>";
        RelatorioVendas.Caixa f = fechamento();
        String html = ComprovanteFechamento.html(new RelatorioVendas.Caixa(f.caixaId(), ataque, f.dataAbertura(),
                f.dataFechamento(), ataque, ataque, f.vendas(), f.devolucoes(), f.fundoTroco(), f.suprimentos(),
                f.sangrias(), f.formas(), f.totalEsperado(), f.totalContado(), f.diferenca()));
        assertThat(html).doesNotContain("<img").contains("&lt;img src=x onerror=alert(1)&gt;");
    }
}
