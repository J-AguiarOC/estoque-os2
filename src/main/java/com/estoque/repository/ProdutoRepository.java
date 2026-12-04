package com.estoque.repository;

import com.estoque.dto.EstoqueValorItem;
import com.estoque.model.Produto;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProdutoRepository extends JpaRepository<Produto, Long> {

    boolean existsBySku(String sku);

    boolean existsBySkuAndIdNot(String sku, Long id);

    boolean existsByCodigoBarras(String codigoBarras);

    boolean existsByCodigoBarrasAndIdNot(String codigoBarras, Long id);

    Optional<Produto> findByCodigoBarrasAndAtivoTrue(String codigoBarras);

    /**
     * Parte do nome, parte do SKU ou o código de barras exato (escopo 4.1); inativos só se pedidos.
     * {@code q} já escapado por {@link com.estoque.util.Like#literal}; {@code codigo} é o texto como veio.
     */
    @Query("""
            select p from Produto p
            where (p.ativo = true or :incluirInativos = true)
              and (lower(p.nome) like lower(concat('%', :q, '%')) escape '!'
                   or p.sku like upper(concat('%', :q, '%')) escape '!'
                   or p.codigoBarras = :codigo)
            """)
    Page<Produto> buscar(@Param("q") String q, @Param("codigo") String codigo,
                         @Param("incluirInativos") boolean incluirInativos, Pageable pageable);

    /** SELECT ... FOR UPDATE: quem chegar depois espera e já enxerga o saldo atualizado. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Produto p where p.id = :id")
    Optional<Produto> findByIdForUpdate(@Param("id") Long id);

    /** Trava vários produtos SEMPRE em ordem de id: duas OS concorrentes não geram deadlock. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Produto p where p.id in :ids order by p.id")
    List<Produto> findAllByIdForUpdate(@Param("ids") Collection<Long> ids);

    @Query("select p from Produto p where p.ativo = true and p.quantidadeEstoque <= p.estoqueMinimo "
            + "order by p.quantidadeEstoque, p.nome")
    List<Produto> findAbaixoDoMinimo();

    /**
     * Itens do valor do estoque como projeção (AUDITORIA #23): só as colunas usadas, sem entidades no
     * contexto de persistência. Os totais são somados desta mesma lista, para baterem com as linhas.
     */
    @Query("""
            select new com.estoque.dto.EstoqueValorItem(p.id, p.sku, p.nome, p.unidade, p.quantidadeEstoque,
                   p.precoCusto, p.precoVenda)
            from Produto p where p.ativo = true and p.quantidadeEstoque > 0 order by p.nome
            """)
    List<EstoqueValorItem> itensComEstoque();
}
