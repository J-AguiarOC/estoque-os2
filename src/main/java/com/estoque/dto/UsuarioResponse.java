package com.estoque.dto;

import com.estoque.model.Perfil;
import com.estoque.model.Usuario;

import java.time.LocalDateTime;

/** Nunca expõe o hash da senha. */
public record UsuarioResponse(Long id, String login, String nome, Perfil perfil, boolean ativo,
                              LocalDateTime dataCriacao) {

    public static UsuarioResponse from(Usuario u) {
        return new UsuarioResponse(u.getId(), u.getLogin(), u.getNome(), u.getPerfil(), u.isAtivo(),
                u.getDataCriacao());
    }
}
