package com.estoque.repository;

import com.estoque.model.StatusVenda;
import com.estoque.model.Venda;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface VendaRepository extends JpaRepository<Venda, Long> {

    Optional<Venda> findByChaveIdempotencia(String chaveIdempotencia);

    /** Venda + operador + itens numa consulta; pagamentos e devoluções (poucos) vêm sob demanda. */
    @EntityGraph(attributePaths = {"operador", "itens"})
    @Query("select v from Venda v where v.id = :id")
    Optional<Venda> findDetalheById(@Param("id") Long id);

    /**
     * Histórico: filtros opcionais (nulo = todos) e período [inicio, fim) sempre preenchido pelo serviço.
     * Mais recentes primeiro. {@code v.caixa.id} lê a chave estrangeira, sem join com caixas.
     */
    @EntityGraph(attributePaths = "operador")
    @Query("""
            select v from Venda v
            where v.dataHora >= :inicio and v.dataHora < :fim
              and (:status is null or v.status = :status)
              and (:numero is null or v.numero = :numero)
              and (:caixaId is null or v.caixa.id = :caixaId)
              and (:operador is null or v.operador.login = :operador)
              and (:clienteId is null or v.clienteId = :clienteId)
            order by v.dataHora desc, v.id desc
            """)
    Page<Venda> buscar(@Param("inicio") LocalDateTime inicio, @Param("fim") LocalDateTime fim,
                       @Param("status") StatusVenda status, @Param("numero") Long numero,
                       @Param("caixaId") Long caixaId, @Param("operador") String operadorLogin,
                       @Param("clienteId") Long clienteId, Pageable pageable);

    /** SELECT ... FOR UPDATE: duas devoluções da mesma venda passam uma de cada vez. Sem fetch join. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Venda v where v.id = :id")
    Optional<Venda> findByIdForUpdate(@Param("id") Long id);

    /** Consulta escalar: descobre o caixa da venda sem carregá-la (a venda só é lida depois de travada). */
    @Query("select v.caixa.id from Venda v where v.id = :id")
    Optional<Long> findCaixaIdById(@Param("id") Long id);

    /** O produto já foi vendido alguma vez (ex.: impede trocar a unidade de um produto com histórico). */
    @Query("select count(i) > 0 from ItemVenda i where i.produto.id = :produtoId")
    boolean existeItemComProduto(@Param("produtoId") Long produtoId);

    /** Só os ids: os produtos são travados antes de os itens da venda serem carregados. */
    @Query("select i.produto.id from ItemVenda i where i.venda.id = :vendaId")
    List<Long> findProdutoIdsByVendaId(@Param("vendaId") Long vendaId);

    /**
     * Recebido em vendas deste caixa, por forma (dinheiro já líquido de troco). Conta também as vendas
     * canceladas depois: o dinheiro entrou, e o reembolso sai pelos {@link #reembolsosPorForma}.
     */
    @Query("""
            select new com.estoque.repository.TotalPorForma(p.forma, sum(p.valor))
            from Pagamento p join p.venda v
            where v.caixa.id = :caixaId
            group by p.forma
            """)
    List<TotalPorForma> totaisPorForma(@Param("caixaId") Long caixaId);

    /** Reembolsos de cancelamentos e devoluções que saíram deste caixa, por forma. */
    @Query("""
            select new com.estoque.repository.TotalPorForma(r.forma, sum(r.valor))
            from Reembolso r join r.devolucao d
            where d.caixa.id = :caixaId
            group by r.forma
            """)
    List<TotalPorForma> reembolsosPorForma(@Param("caixaId") Long caixaId);
}
