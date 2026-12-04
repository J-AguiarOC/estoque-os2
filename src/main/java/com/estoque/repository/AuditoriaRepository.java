package com.estoque.repository;

import com.estoque.model.AcaoAuditada;
import com.estoque.model.Auditoria;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;

public interface AuditoriaRepository extends JpaRepository<Auditoria, Long> {

    /** Período obrigatório (o serviço abre quando não pedido); os demais filtros, nulo = todos. Mais recentes primeiro. */
    @Query("""
            select a from Auditoria a
            where a.dataHora >= :inicio and a.dataHora < :fim
              and (:entidade is null or a.entidade = :entidade)
              and (:entidadeId is null or a.entidadeId = :entidadeId)
              and (:acao is null or a.acao = :acao)
              and (:usuario is null or a.usuarioLogin = :usuario)
            order by a.dataHora desc, a.id desc
            """)
    Page<Auditoria> buscar(@Param("inicio") LocalDateTime inicio, @Param("fim") LocalDateTime fim,
                           @Param("entidade") String entidade, @Param("entidadeId") Long entidadeId,
                           @Param("acao") AcaoAuditada acao, @Param("usuario") String usuario,
                           Pageable pageable);
}
