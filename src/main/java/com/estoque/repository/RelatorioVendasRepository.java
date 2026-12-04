package com.estoque.repository;

import com.estoque.model.Caixa;
import com.estoque.model.Devolucao;
import com.estoque.model.ItemDevolucao;
import com.estoque.model.Produto;
import com.estoque.model.StatusCaixa;
import com.estoque.model.Venda;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/**
 * Consultas dos relatórios de vendas e caixa. Somas feitas no banco; período semiaberto [inicio, fim).
 * Vendas filtram pela data da venda; devoluções e reembolsos, pela data da devolução (ver
 * {@link com.estoque.dto.RelatorioVendas}). {@code operador} nulo = todos; nas devoluções, é o operador
 * da venda original, menos nos reembolsos por forma, que contam para o operador do caixa de onde o dinheiro
 * saiu, como no fechamento (AUDITORIA #47). As linhas vêm como Object[] na ordem do select.
 */
public interface RelatorioVendasRepository extends Repository<Venda, Long> {

    /**
     * dia, nº de vendas, bruto, descontos (itens + venda), total vendido, nº de canceladas, total das
     * canceladas (estas duas, para o ticket médio).
     */
    @Query("""
            select cast(v.dataHora as LocalDate), count(v), sum(v.subtotal),
                   sum(v.descontoItens + v.descontoVenda), sum(v.total),
                   sum(case when v.status = com.estoque.model.StatusVenda.CANCELADA then 1 else 0 end),
                   sum(case when v.status = com.estoque.model.StatusVenda.CANCELADA then v.total else 0 end)
            from Venda v
            where v.dataHora >= :inicio and v.dataHora < :fim
              and (:operador is null or v.operador.login = :operador)
            group by cast(v.dataHora as LocalDate)
            """)
    List<Object[]> vendasPorDia(@Param("inicio") LocalDateTime inicio, @Param("fim") LocalDateTime fim,
                                @Param("operador") String operador);

    /** dia, nº de devoluções (e cancelamentos), valor devolvido. */
    @Query("""
            select cast(d.dataHora as LocalDate), count(d), sum(d.valor)
            from Devolucao d
            where d.dataHora >= :inicio and d.dataHora < :fim
              and (:operador is null or d.venda.operador.login = :operador)
            group by cast(d.dataHora as LocalDate)
            """)
    List<Object[]> devolucoesPorDia(@Param("inicio") LocalDateTime inicio, @Param("fim") LocalDateTime fim,
                                    @Param("operador") String operador);

    /** forma, nº de vendas com a forma, valor aplicado às vendas (dinheiro já sem troco). */
    @Query("""
            select p.forma, count(distinct v.id), sum(p.valor)
            from Pagamento p join p.venda v
            where v.dataHora >= :inicio and v.dataHora < :fim
              and (:operador is null or v.operador.login = :operador)
            group by p.forma
            """)
    List<Object[]> pagamentosPorForma(@Param("inicio") LocalDateTime inicio, @Param("fim") LocalDateTime fim,
                                      @Param("operador") String operador);

    /** forma, nº de devoluções com a forma, valor reembolsado (operador = dono do caixa do reembolso). */
    @Query("""
            select r.forma, count(distinct d.id), sum(r.valor)
            from Reembolso r join r.devolucao d
            where d.dataHora >= :inicio and d.dataHora < :fim
              and (:operador is null or d.caixa.operador.login = :operador)
            group by r.forma
            """)
    List<Object[]> reembolsosPorForma(@Param("inicio") LocalDateTime inicio, @Param("fim") LocalDateTime fim,
                                      @Param("operador") String operador);

    /** Devoluções do período pelo operador do caixa de onde saiu o reembolso (total do relatório por forma). */
    @Query("""
            select count(d) from Devolucao d
            where d.dataHora >= :inicio and d.dataHora < :fim
              and (:operador is null or d.caixa.operador.login = :operador)
            """)
    long contarDevolucoesPeloCaixa(@Param("inicio") LocalDateTime inicio, @Param("fim") LocalDateTime fim,
                                   @Param("operador") String operador);

    /** login, nome, nº de vendas, total vendido, nº de canceladas, total das canceladas. */
    @Query("""
            select o.login, o.nome, count(v), sum(v.total),
                   sum(case when v.status = com.estoque.model.StatusVenda.CANCELADA then 1 else 0 end),
                   sum(case when v.status = com.estoque.model.StatusVenda.CANCELADA then v.total else 0 end)
            from Venda v join v.operador o
            where v.dataHora >= :inicio and v.dataHora < :fim
              and (:operador is null or o.login = :operador)
            group by o.login, o.nome
            """)
    List<Object[]> vendasPorOperador(@Param("inicio") LocalDateTime inicio, @Param("fim") LocalDateTime fim,
                                     @Param("operador") String operador);

    /** login, nome, nº de devoluções, valor devolvido (operador da venda original). */
    @Query("""
            select o.login, o.nome, count(d), sum(d.valor)
            from Devolucao d join d.venda v join v.operador o
            where d.dataHora >= :inicio and d.dataHora < :fim
              and (:operador is null or o.login = :operador)
            group by o.login, o.nome
            """)
    List<Object[]> devolucoesPorOperador(@Param("inicio") LocalDateTime inicio, @Param("fim") LocalDateTime fim,
                                         @Param("operador") String operador);

    /**
     * Itens das vendas do período, para ratear o desconto da venda em Java (como na devolução):
     * venda id, desconto da venda, produto id, quantidade, total do item. Na ordem dos itens de cada venda.
     */
    @Query("""
            select v.id, v.descontoVenda, i.produto.id, i.quantidade, i.total
            from ItemVenda i join i.venda v
            where v.dataHora >= :inicio and v.dataHora < :fim
              and (:operador is null or v.operador.login = :operador)
            order by v.id, i.id
            """)
    List<Object[]> itensVendidos(@Param("inicio") LocalDateTime inicio, @Param("fim") LocalDateTime fim,
                                 @Param("operador") String operador);

    /** produto id, quantidade devolvida, valor devolvido (líquido, já rateado na devolução). */
    @Query("""
            select iv.produto.id, sum(i.quantidade), sum(i.valor)
            from ItemDevolucao i join i.itemVenda iv join i.devolucao d
            where d.dataHora >= :inicio and d.dataHora < :fim
              and (:operador is null or d.venda.operador.login = :operador)
            group by iv.produto.id
            """)
    List<Object[]> itensDevolvidos(@Param("inicio") LocalDateTime inicio, @Param("fim") LocalDateTime fim,
                                   @Param("operador") String operador);

    @Query("select p from Produto p where p.id in :ids")
    List<Produto> produtos(@Param("ids") Collection<Long> ids);

    /** Cancelamentos e devoluções do período, com a venda, o operador dela e os reembolsos. */
    @Query("""
            select distinct d from Devolucao d
              join fetch d.venda v join fetch v.operador o left join fetch d.reembolsos
            where d.dataHora >= :inicio and d.dataHora < :fim
              and (:operador is null or o.login = :operador)
            order by d.dataHora, d.id
            """)
    List<Devolucao> devolucoes(@Param("inicio") LocalDateTime inicio, @Param("fim") LocalDateTime fim,
                               @Param("operador") String operador);

    @Query("""
            select i from ItemDevolucao i join fetch i.itemVenda
            where i.devolucao.id in :ids order by i.id
            """)
    List<ItemDevolucao> itensDasDevolucoes(@Param("ids") Collection<Long> ids);

    /** Caixas fechados no período (pela data de fechamento), com operador e conferências. */
    @Query("""
            select distinct c from Caixa c join fetch c.operador o left join fetch c.conferencias
            where c.status = :fechado and c.dataFechamento >= :inicio and c.dataFechamento < :fim
              and (:operador is null or o.login = :operador)
            order by c.dataFechamento, c.id
            """)
    List<Caixa> caixasFechados(@Param("fechado") StatusCaixa fechado, @Param("inicio") LocalDateTime inicio,
                               @Param("fim") LocalDateTime fim, @Param("operador") String operador);

    /** caixa id, tipo (SANGRIA/SUPRIMENTO), soma. */
    @Query("""
            select m.caixa.id, m.tipo, sum(m.valor) from MovimentoCaixa m
            where m.caixa.id in :ids group by m.caixa.id, m.tipo
            """)
    List<Object[]> movimentosPorCaixa(@Param("ids") Collection<Long> ids);

    /** caixa id, forma, recebido em vendas (dinheiro já sem troco). */
    @Query("""
            select v.caixa.id, p.forma, sum(p.valor) from Pagamento p join p.venda v
            where v.caixa.id in :ids group by v.caixa.id, p.forma
            """)
    List<Object[]> recebidoPorCaixa(@Param("ids") Collection<Long> ids);

    /** caixa id, forma, reembolsado (de onde saiu o dinheiro: o caixa da devolução). */
    @Query("""
            select d.caixa.id, r.forma, sum(r.valor) from Reembolso r join r.devolucao d
            where d.caixa.id in :ids group by d.caixa.id, r.forma
            """)
    List<Object[]> reembolsadoPorCaixa(@Param("ids") Collection<Long> ids);

    @Query("select v.caixa.id, count(v) from Venda v where v.caixa.id in :ids group by v.caixa.id")
    List<Object[]> vendasPorCaixa(@Param("ids") Collection<Long> ids);

    @Query("select d.caixa.id, count(d) from Devolucao d where d.caixa.id in :ids group by d.caixa.id")
    List<Object[]> devolucoesPorCaixa(@Param("ids") Collection<Long> ids);
}
