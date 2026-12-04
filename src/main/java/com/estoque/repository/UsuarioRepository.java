package com.estoque.repository;

import com.estoque.model.Perfil;
import com.estoque.model.Usuario;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    Optional<Usuario> findByLogin(String login);

    boolean existsByLogin(String login);

    /**
     * Trava a linha do usuário. Toda alteração de usuário passa por aqui: sem isso, uma troca de senha
     * simultânea a uma troca de perfil gravaria por cima o perfil antigo (o Hibernate grava todas as colunas).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuario u where u.id = :id")
    Optional<Usuario> findByIdForUpdate(@Param("id") Long id);

    /**
     * Trava os usuários ativos do perfil (em ordem de id). Duas desativações ou rebaixamentos simultâneos
     * de ADMINs diferentes passam um de cada vez, e o segundo já conta sem o primeiro (AUDITORIA #17).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuario u where u.perfil = :perfil and u.ativo = true order by u.id")
    List<Usuario> travarAtivos(@Param("perfil") Perfil perfil);
}
