package com.estoque.repository;

import com.estoque.dto.ConsumoProduto;
import com.estoque.model.MovimentacaoEstoque;
import com.estoque.model.TipoMovimentacao;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface MovimentacaoRepository extends JpaRepository<MovimentacaoEstoque, Long> {

    Page<MovimentacaoEstoque> findByProdutoIdOrderByDataMovimentacaoDescIdDesc(Long produtoId, Pageable pageable);

    /** Agregação feita no banco; período semiaberto [inicio, fim). Já vem ordenado do maior para o menor. */
    @Query("""
            select new com.estoque.dto.ConsumoProduto(p.id, p.sku, p.nome, sum(m.valorTotal))
            from MovimentacaoEstoque m join m.produto p
            where m.tipo = :tipo and m.dataMovimentacao >= :inicio and m.dataMovimentacao < :fim
            group by p.id, p.sku, p.nome
            having sum(m.valorTotal) > 0
            order by sum(m.valorTotal) desc
            """)
    List<ConsumoProduto> consumoPorProduto(@Param("tipo") TipoMovimentacao tipo,
                                           @Param("inicio") LocalDateTime inicio,
                                           @Param("fim") LocalDateTime fim);
}
