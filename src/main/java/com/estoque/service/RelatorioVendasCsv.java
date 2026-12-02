package com.estoque.service;

import com.estoque.dto.RelatorioVendas;
import com.estoque.dto.RelatorioVendas.Dia;
import com.estoque.dto.RelatorioVendas.Forma;
import com.estoque.dto.RelatorioVendas.FormaCaixa;
import com.estoque.dto.RelatorioVendas.Operador;
import com.estoque.dto.RelatorioVendas.TotalCaixas;
import com.estoque.dto.RelatorioVendas.TotalDevolucoes;
import com.estoque.model.FormaPagamento;
import com.estoque.model.TipoDevolucao;
import com.estoque.util.Csv;
import com.estoque.util.Dinheiro;
import com.estoque.util.Quantidade;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * CSV dos relatórios de vendas (Excel pt-BR, via {@link Csv}): uma linha por item do relatório e a
 * linha "Total" no fim. Datas no formato brasileiro. Funções puras sobre os DTOs.
 */
public final class RelatorioVendasCsv {

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final String TOTAL = "Total";

    private RelatorioVendasCsv() {
    }

    public static byte[] porDia(RelatorioVendas<Dia, Dia> r) {
        List<List<Object>> linhas = new ArrayList<>();
        for (Dia d : r.linhas()) {
            linhas.add(dia(data(d.dia()), d));
        }
        linhas.add(dia(TOTAL, r.total()));
        return Csv.gerar(List.of("Dia", "Vendas", "Bruto", "Descontos", "Vendido", "Devoluções", "Devolvido",
                "Líquido", "Ticket médio"), linhas);
    }

    private static List<Object> dia(String rotulo, Dia d) {
        return Arrays.asList(rotulo, d.vendas(), d.bruto(), d.descontos(), d.vendido(), d.devolucoes(), d.devolvido(),
                d.liquido(), d.ticketMedio());
    }

    public static byte[] porForma(RelatorioVendas<Forma, Forma> r) {
        List<List<Object>> linhas = new ArrayList<>();
        for (Forma f : r.linhas()) {
            linhas.add(forma(Comprovante.nomeForma(f.forma()), f));
        }
        linhas.add(forma(TOTAL, r.total()));
        return Csv.gerar(List.of("Forma", "Vendas", "Recebido", "Devoluções", "Reembolsado", "Líquido"), linhas);
    }

    private static List<Object> forma(String rotulo, Forma f) {
        return Arrays.asList(rotulo, f.vendas(), f.recebido(), f.devolucoes(), f.reembolsado(), f.liquido());
    }

    public static byte[] porOperador(RelatorioVendas<Operador, Operador> r) {
        List<List<Object>> linhas = new ArrayList<>();
        for (Operador o : r.linhas()) {
            linhas.add(operador(o.operador(), o.nome(), o));
        }
        linhas.add(operador(TOTAL, null, r.total()));
        return Csv.gerar(List.of("Operador", "Nome", "Vendas", "Vendido", "Devoluções", "Devolvido", "Líquido",
                "Ticket médio"), linhas);
    }

    private static List<Object> operador(String login, String nome, Operador o) {
        return Arrays.asList(login, nome, o.vendas(), o.vendido(), o.devolucoes(), o.devolvido(), o.liquido(),
                o.ticketMedio());
    }

    public static byte[] porProduto(RelatorioVendas<RelatorioVendas.Produto, RelatorioVendas.Produto> r) {
        List<List<Object>> linhas = new ArrayList<>();
        int posicao = 1;
        for (RelatorioVendas.Produto p : r.linhas()) {
            linhas.add(Arrays.asList(posicao++, p.sku(), p.nome(), p.unidade().name(), p.quantidadeVendida(),
                    p.valorVendido(), p.quantidadeDevolvida(), p.valorDevolvido(), p.quantidadeLiquida(),
                    p.valorLiquido()));
        }
        RelatorioVendas.Produto t = r.total();
        linhas.add(Arrays.asList(null, TOTAL, null, null, null, t.valorVendido(), null, t.valorDevolvido(), null,
                t.valorLiquido()));
        return Csv.gerar(List.of("Posição", "SKU", "Produto", "Unidade", "Qtd vendida", "Valor vendido",
                "Qtd devolvida", "Valor devolvido", "Qtd líquida", "Valor líquido"), linhas);
    }

    /** Uma linha por cancelamento ou devolução, com o reembolso aberto por forma. */
    public static byte[] devolucoes(RelatorioVendas<RelatorioVendas.Devolucao, TotalDevolucoes> r) {
        List<List<Object>> linhas = new ArrayList<>();
        for (RelatorioVendas.Devolucao d : r.linhas()) {
            List<Object> linha = new ArrayList<>(Arrays.asList(dataHora(d.dataHora()), tipo(d.tipo()), d.vendaNumero(),
                    d.operador(), d.usuario(), d.motivo(), d.caixaId(), itens(d), d.valor()));
            for (FormaPagamento forma : FormaPagamento.values()) {
                linha.add(somaForma(d.reembolsos(), forma));
            }
            linhas.add(linha);
        }
        List<Object> total = new ArrayList<>(Arrays.asList(TOTAL, null, null, null, null, null, null, null,
                r.total().valor()));
        for (FormaPagamento forma : FormaPagamento.values()) {
            total.add(somaForma(r.total().porForma(), forma));
        }
        linhas.add(total);
        List<String> cabecalho = new ArrayList<>(List.of("Data", "Tipo", "Venda nº", "Operador da venda",
                "Feito por", "Motivo", "Caixa do reembolso", "Itens", "Valor"));
        for (FormaPagamento forma : FormaPagamento.values()) {
            cabecalho.add("Reembolso " + Comprovante.nomeForma(forma));
        }
        return Csv.gerar(cabecalho, linhas);
    }

    private static String itens(RelatorioVendas.Devolucao d) {
        return d.itens().stream()
                .map(i -> i.sku() + " " + Quantidade.formatar(i.quantidade(), i.unidade()))
                .collect(Collectors.joining(", "));
    }

    private static BigDecimal somaForma(List<RelatorioVendas.Reembolso> reembolsos, FormaPagamento forma) {
        return reembolsos.stream().filter(x -> x.forma() == forma).map(RelatorioVendas.Reembolso::valor)
                .reduce(Dinheiro.ZERO, BigDecimal::add);
    }

    /**
     * Uma linha por caixa e forma de pagamento (formato longo, bom para tabela dinâmica). Fundo,
     * suprimentos e sangrias só na linha do dinheiro, onde entram no esperado.
     */
    public static byte[] caixas(RelatorioVendas<RelatorioVendas.Caixa, TotalCaixas> r) {
        List<List<Object>> linhas = new ArrayList<>();
        for (RelatorioVendas.Caixa c : r.linhas()) {
            for (FormaCaixa f : c.formas()) {
                boolean dinheiro = f.forma() == FormaPagamento.DINHEIRO;
                linhas.add(Arrays.asList(c.caixaId(), c.operador(), dataHora(c.dataAbertura()),
                        dataHora(c.dataFechamento()), c.fechadoPor(), Comprovante.nomeForma(f.forma()),
                        dinheiro ? c.fundoTroco() : null, dinheiro ? c.suprimentos() : null,
                        dinheiro ? c.sangrias() : null, f.vendas(), f.reembolsos(), f.esperado(), f.contado(),
                        f.diferenca()));
            }
        }
        for (FormaCaixa f : r.total().formas()) {
            linhas.add(Arrays.asList(null, TOTAL, null, null, null, Comprovante.nomeForma(f.forma()), null, null, null,
                    f.vendas(), f.reembolsos(), f.esperado(), f.contado(), f.diferenca()));
        }
        return Csv.gerar(List.of("Caixa", "Operador", "Abertura", "Fechamento", "Fechado por", "Forma",
                "Fundo de troco", "Suprimentos", "Sangrias", "Vendas", "Reembolsos", "Esperado", "Contado",
                "Diferença"), linhas);
    }

    /** Nome do arquivo com o período: vendas-por-dia_2026-12-01_2026-12-31.csv. */
    public static String arquivo(String nome, RelatorioVendas<?, ?> r) {
        return "%s_%s_%s.csv".formatted(nome, r.de(), r.ate());
    }

    private static String tipo(TipoDevolucao tipo) {
        return tipo == TipoDevolucao.CANCELAMENTO ? "Cancelamento" : "Devolução";
    }

    private static String data(LocalDate d) {
        return d == null ? null : d.format(DATA);
    }

    private static String dataHora(LocalDateTime d) {
        return d == null ? null : d.format(Comprovante.DATA_HORA);
    }
}
