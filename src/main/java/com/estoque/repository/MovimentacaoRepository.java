package com.estoque.repository;

import com.estoque.dto.ConsumoProduto;
import com.estoque.model.MovimentacaoEstoque;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface MovimentacaoRepository extends JpaRepository<MovimentacaoEstoque, Long> {

    Page<MovimentacaoEstoque> findByProdutoIdOrderByDataMovimentacaoDescIdDesc(Long produtoId, Pageable pageable);

    /**
     * Consumo por produto: valor das SAÍDAS menos o das devoluções de venda (ENTRADA com origem VENDA), as
     * duas pelo preço praticado e na data em que aconteceram. Item vendido e devolvido não é consumo.
     * Agregação feita no banco; período semiaberto [inicio, fim). Já vem ordenado do maior para o menor.
     */
    @Query("""
            select new com.estoque.dto.ConsumoProduto(p.id, p.sku, p.nome,
                   sum(case when m.tipo = com.estoque.model.TipoMovimentacao.SAIDA then m.valorTotal
                            else -m.valorTotal end))
            from MovimentacaoEstoque m join m.produto p
            where m.dataMovimentacao >= :inicio and m.dataMovimentacao < :fim
              and (m.tipo = com.estoque.model.TipoMovimentacao.SAIDA
                   or (m.tipo = com.estoque.model.TipoMovimentacao.ENTRADA
                       and m.origem = com.estoque.model.OrigemMovimentacao.VENDA))
            group by p.id, p.sku, p.nome
            having sum(case when m.tipo = com.estoque.model.TipoMovimentacao.SAIDA then m.valorTotal
                            else -m.valorTotal end) > 0
            order by sum(case when m.tipo = com.estoque.model.TipoMovimentacao.SAIDA then m.valorTotal
                              else -m.valorTotal end) desc
            """)
    List<ConsumoProduto> consumoPorProduto(@Param("inicio") LocalDateTime inicio,
                                           @Param("fim") LocalDateTime fim);
}
