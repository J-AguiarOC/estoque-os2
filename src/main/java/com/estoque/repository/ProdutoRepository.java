package com.estoque.repository;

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

    @Query("""
            select p from Produto p
            where p.ativo = true
              and (lower(p.nome) like lower(concat('%', :q, '%')) or p.sku like upper(concat('%', :q, '%')))
            """)
    Page<Produto> buscar(@Param("q") String q, Pageable pageable);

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

    @Query("select p from Produto p where p.ativo = true and p.quantidadeEstoque > 0 order by p.nome")
    List<Produto> findComEstoque();
}
