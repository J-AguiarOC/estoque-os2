package com.estoque.repository;

import com.estoque.model.Auditoria;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuditoriaRepository extends JpaRepository<Auditoria, Long> {

    /** Filtros opcionais (nulo = todos); mais recentes primeiro. */
    @Query("""
            select a from Auditoria a
            where (:entidade is null or a.entidade = :entidade)
              and (:entidadeId is null or a.entidadeId = :entidadeId)
            order by a.dataHora desc, a.id desc
            """)
    Page<Auditoria> buscar(@Param("entidade") String entidade, @Param("entidadeId") Long entidadeId,
                           Pageable pageable);
}
