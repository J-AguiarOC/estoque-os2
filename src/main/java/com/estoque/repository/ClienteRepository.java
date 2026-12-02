package com.estoque.repository;

import com.estoque.model.Cliente;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ClienteRepository extends JpaRepository<Cliente, Long> {

    boolean existsByDocumento(String documento);

    boolean existsByDocumentoAndIdNot(String documento, Long id);

    /**
     * Parte do nome, ou o começo do documento (sem pontuação); {@code doc} vazio não filtra por documento.
     * Inativos só se pedidos.
     */
    @Query("""
            select c from Cliente c
            where (c.ativo = true or :incluirInativos = true)
              and (lower(c.nome) like lower(concat('%', :q, '%'))
                   or (:doc <> '' and c.documento like concat(:doc, '%')))
            """)
    Page<Cliente> buscar(@Param("q") String q, @Param("doc") String documento,
                         @Param("incluirInativos") boolean incluirInativos, Pageable pageable);
}
