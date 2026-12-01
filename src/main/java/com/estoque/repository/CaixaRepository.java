package com.estoque.repository;

import com.estoque.model.Caixa;
import com.estoque.model.StatusCaixa;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface CaixaRepository extends JpaRepository<Caixa, Long> {

    /** O caixa aberto do operador (no máximo um, pelo UNIQUE em operador_aberto_id). */
    @Query("select c.id from Caixa c where c.operadorAbertoId = :operadorId")
    Optional<Long> findIdAbertoDoOperador(@Param("operadorId") Long operadorId);

    /**
     * SELECT ... FOR UPDATE: sangria, suprimento e fechamento (e a venda, na etapa 4C) passam um de cada vez.
     * Sem fetch join de propósito: FOR UPDATE não combina com o lado opcional de um outer join no PostgreSQL.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Caixa c where c.id = :id")
    Optional<Caixa> findByIdForUpdate(@Param("id") Long id);

    /** Caixa + operador + movimentos numa consulta; as conferências (4 linhas) vêm sob demanda. */
    @EntityGraph(attributePaths = {"operador", "movimentos"})
    @Query("select c from Caixa c where c.id = :id")
    Optional<Caixa> findDetalheById(@Param("id") Long id);

    /** Filtros opcionais (nulo = todos); mais recentes primeiro. */
    @EntityGraph(attributePaths = "operador")
    @Query("""
            select c from Caixa c
            where (:status is null or c.status = :status)
              and (:operador is null or c.operador.login = :operador)
            order by c.dataAbertura desc, c.id desc
            """)
    Page<Caixa> buscar(@Param("status") StatusCaixa status, @Param("operador") String operadorLogin,
                       Pageable pageable);
}
