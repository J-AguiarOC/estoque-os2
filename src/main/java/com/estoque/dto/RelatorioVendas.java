package com.estoque.dto;

import com.estoque.model.FormaPagamento;
import com.estoque.model.TipoDevolucao;
import com.estoque.model.UnidadeMedida;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Relatórios de vendas e caixa (escopo 4.6). Todos têm o mesmo envelope: o filtro aplicado, as linhas e
 * a linha de total.
 * <p>
 * <b>Regra de datas:</b> cada valor entra no dia em que aconteceu, como no caixa. A venda conta no dia
 * da venda; o cancelamento e a devolução, no dia em que foram feitos (não no da venda original). Assim
 * a soma por forma, por dia, por operador e por produto dá sempre vendido − devolvido do período.
 * Devoluções são atribuídas ao operador da venda original; no relatório por forma, os reembolsos contam
 * para o operador do caixa de onde o dinheiro saiu, como no fechamento do caixa.
 * <p>
 * <b>Período:</b> até 366 dias; datas entre 2000 e 2999. <b>Ticket médio</b> = (vendido − total das vendas
 * canceladas) ÷ vendas não canceladas; a contagem de vendas inclui as canceladas, que voltam em devolvido.
 *
 * @param operador o filtro efetivo (o CAIXA sempre recebe o próprio login)
 */
public record RelatorioVendas<L, T>(LocalDate de, LocalDate ate, String operador, List<L> linhas, T total) {

    /**
     * Um dia (ou o total, com {@code dia} nulo). vendido = soma dos totais das vendas (já sem descontos);
     * devolvido = cancelamentos e devoluções feitos no dia; liquido = vendido − devolvido.
     */
    public record Dia(LocalDate dia, long vendas, BigDecimal bruto, BigDecimal descontos, BigDecimal vendido,
                      long devolucoes, BigDecimal devolvido, BigDecimal liquido, BigDecimal ticketMedio) {
    }

    /**
     * Uma forma de pagamento (ou o total, com {@code forma} nula). recebido = parte aplicada às vendas
     * (o dinheiro já sem o troco); reembolsado = o que voltou ao cliente nessa forma.
     */
    public record Forma(FormaPagamento forma, long vendas, BigDecimal recebido, long devolucoes,
                        BigDecimal reembolsado, BigDecimal liquido) {
    }

    /** Um operador (ou o total, com {@code operador} nulo). */
    public record Operador(String operador, String nome, long vendas, BigDecimal vendido, long devolucoes,
                           BigDecimal devolvido, BigDecimal liquido, BigDecimal ticketMedio) {
    }

    /**
     * Um produto, do mais vendido (valor líquido) para o menos. O valor tem o rateio do desconto da venda,
     * igual ao da devolução. No total, as quantidades ficam nulas (unidades diferentes não se somam).
     */
    public record Produto(Long produtoId, String sku, String nome, UnidadeMedida unidade,
                          BigDecimal quantidadeVendida, BigDecimal valorVendido,
                          BigDecimal quantidadeDevolvida, BigDecimal valorDevolvido,
                          BigDecimal quantidadeLiquida, BigDecimal valorLiquido) {
    }

    /** Cancelamento ou devolução. {@code operador}: quem fez a venda; {@code usuario}: quem estornou. */
    public record Devolucao(Long id, LocalDateTime dataHora, TipoDevolucao tipo, Long vendaId, Long vendaNumero,
                            String operador, String usuario, String motivo, Long caixaId, BigDecimal valor,
                            List<ItemDevolvido> itens, List<Reembolso> reembolsos) {
    }

    public record ItemDevolvido(String sku, String nome, UnidadeMedida unidade, BigDecimal quantidade,
                                BigDecimal valor) {
    }

    public record Reembolso(FormaPagamento forma, BigDecimal valor) {
    }

    public record TotalDevolucoes(long cancelamentos, long devolucoes, BigDecimal valor, List<Reembolso> porForma) {
    }

    /**
     * Fechamento de um caixa. Por forma: vendas − reembolsos (+ fundo + suprimentos − sangrias, no dinheiro)
     * = esperado; diferença = contado − esperado (positiva: sobra; negativa: falta).
     */
    public record Caixa(Long caixaId, String operador, LocalDateTime dataAbertura, LocalDateTime dataFechamento,
                        String fechadoPor, String observacao, long vendas, long devolucoes, BigDecimal fundoTroco,
                        BigDecimal suprimentos, BigDecimal sangrias, List<FormaCaixa> formas,
                        BigDecimal totalEsperado, BigDecimal totalContado, BigDecimal diferenca) {
    }

    public record FormaCaixa(FormaPagamento forma, BigDecimal vendas, BigDecimal reembolsos, BigDecimal esperado,
                             BigDecimal contado, BigDecimal diferenca) {
    }

    public record TotalCaixas(long caixas, List<FormaCaixa> formas, BigDecimal esperado, BigDecimal contado,
                              BigDecimal diferenca) {
    }
}
