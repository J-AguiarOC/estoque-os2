package com.estoque.repository;

import com.estoque.model.Cliente;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ClienteRepository extends JpaRepository<Cliente, Long> {

    /** Ativo ou inativo: o documento continua ocupado depois da inativação (UNIQUE). */
    Optional<Cliente> findByDocumento(String documento);

    /**
     * Parte do nome, ou o documento (sem pontuação): o começo dele se {@code docExato} for falso, só o
     * documento inteiro se verdadeiro. {@code q} e {@code doc} já escapados por
     * {@link com.estoque.util.Like#literal} (documento válido só tem 0-9 e A-Z, então o escape não muda a
     * comparação exata). {@code doc} vazio não filtra por documento. Inativos só se pedidos.
     */
    @Query("""
            select c from Cliente c
            where (c.ativo = true or :incluirInativos = true)
              and (lower(c.nome) like lower(concat('%', :q, '%')) escape '!'
                   or (:doc <> '' and :docExato = false and c.documento like concat(:doc, '%') escape '!')
                   or (:doc <> '' and :docExato = true and c.documento = :doc))
            """)
    Page<Cliente> buscar(@Param("q") String q, @Param("doc") String documento, @Param("docExato") boolean docExato,
                         @Param("incluirInativos") boolean incluirInativos, Pageable pageable);
}
