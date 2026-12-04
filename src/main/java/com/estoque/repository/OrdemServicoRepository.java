package com.estoque.repository;

import com.estoque.model.OrdemServico;
import com.estoque.model.StatusOrdemServico;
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

public interface OrdemServicoRepository extends JpaRepository<OrdemServico, Long> {

    /**
     * Lista com filtros opcionais (nulo = todos). {@code q} vazio não filtra; senão casa parte do nome do
     * cliente (com ! % _ escapados por !) ou, se {@code numero} vier, o número exato da OS. A ordem vem do Pageable (lista branca no
     * controller). Não toca nos itens.
     */
    @Query("""
            select o from OrdemServico o
            where o.dataAbertura >= :inicio and o.dataAbertura < :fim
              and (:status is null or o.status = :status)
              and (:clienteId is null or o.clienteId = :clienteId)
              and (:q = '' or lower(o.cliente) like lower(concat('%', :q, '%')) escape '!'
                   or (:numero is not null and o.id = :numero))
            """)
    Page<OrdemServico> buscar(@Param("inicio") LocalDateTime inicio, @Param("fim") LocalDateTime fim,
                              @Param("status") StatusOrdemServico status, @Param("clienteId") Long clienteId,
                              @Param("q") String q, @Param("numero") Long numero, Pageable pageable);

    /**
     * Trava a linha da OS (sem itens). Toda mudança de OS começa aqui; na finalização, os produtos são
     * travados depois dela, em ordem de id (AUDITORIA #3). Nenhum outro fluxo trava OS: não há ciclo.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from OrdemServico o where o.id = :id")
    Optional<OrdemServico> findByIdForUpdate(@Param("id") Long id);

    /** OS + itens + produtos em uma única consulta. */
    @EntityGraph(attributePaths = {"itens", "itens.produto"})
    @Query("select o from OrdemServico o where o.id = :id")
    Optional<OrdemServico> findDetalheById(@Param("id") Long id);

    /** A unidade de um produto usado em OS não muda (AUDITORIA #38). */
    @Query("select count(i) > 0 from ItemOrdemServico i where i.produto.id = :produtoId")
    boolean existeItemComProduto(@Param("produtoId") Long produtoId);

    /** Só os ids (consulta escalar): não carrega Produto no contexto antes de travá-lo. */
    @Query("select i.produto.id from ItemOrdemServico i where i.ordemServico.id = :osId")
    List<Long> findProdutoIdsByOrdemServicoId(@Param("osId") Long osId);
}
