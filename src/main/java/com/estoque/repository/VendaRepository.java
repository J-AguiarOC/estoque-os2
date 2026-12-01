package com.estoque.repository;

import com.estoque.model.StatusVenda;
import com.estoque.model.Venda;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface VendaRepository extends JpaRepository<Venda, Long> {

    Optional<Venda> findByChaveIdempotencia(String chaveIdempotencia);

    /** Venda + operador + itens numa consulta; os pagamentos (poucos) vêm sob demanda. */
    @EntityGraph(attributePaths = {"operador", "itens"})
    @Query("select v from Venda v where v.id = :id")
    Optional<Venda> findDetalheById(@Param("id") Long id);

    @Query("""
            select new com.estoque.repository.TotalPorForma(p.forma, sum(p.valor))
            from Pagamento p join p.venda v
            where v.caixa.id = :caixaId and v.status = :status
            group by p.forma
            """)
    List<TotalPorForma> totaisPorForma(@Param("caixaId") Long caixaId, @Param("status") StatusVenda status);
}
