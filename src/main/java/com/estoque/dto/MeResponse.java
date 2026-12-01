package com.estoque.dto;

import com.estoque.model.Perfil;
import com.estoque.model.Usuario;

/** Quem está logado: a interface usa para validar o login e montar o menu por perfil. */
public record MeResponse(String login, String nome, Perfil perfil) {

    public static MeResponse from(Usuario u) {
        return new MeResponse(u.getLogin(), u.getNome(), u.getPerfil());
    }
}
