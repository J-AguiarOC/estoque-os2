package com.estoque.repository;

import com.estoque.model.OrdemServico;
import com.estoque.model.StatusOrdemServico;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface OrdemServicoRepository extends JpaRepository<OrdemServico, Long> {

    Page<OrdemServico> findByStatus(StatusOrdemServico status, Pageable pageable);

    /** OS + itens + produtos em uma única consulta. */
    @EntityGraph(attributePaths = {"itens", "itens.produto"})
    @Query("select o from OrdemServico o where o.id = :id")
    Optional<OrdemServico> findDetalheById(@Param("id") Long id);

    /** Só os ids (consulta escalar): não carrega Produto no contexto antes de travá-lo. */
    @Query("select count(i) > 0 from ItemOrdemServico i where i.produto.id = :produtoId")
    boolean existeItemComProduto(@Param("produtoId") Long produtoId);

    @Query("select i.produto.id from ItemOrdemServico i where i.ordemServico.id = :osId")
    List<Long> findProdutoIdsByOrdemServicoId(@Param("osId") Long osId);
}
