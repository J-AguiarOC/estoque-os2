package com.estoque.security;

import com.estoque.model.Perfil;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** Login e perfil de quem fez a requisição (lidos do contexto do Spring Security). */
public final class UsuarioLogado {

    private UsuarioLogado() {
    }

    public static String login() {
        Authentication auth = autenticacao();
        if (auth == null) {
            throw new IllegalStateException("Nenhum usuário autenticado");
        }
        return auth.getName();
    }

    /** Login de quem fez a requisição, ou nulo fora de uma requisição autenticada (rotina interna). */
    public static String loginOuNulo() {
        Authentication auth = autenticacao();
        return auth == null ? null : auth.getName();
    }

    public static boolean possui(Perfil perfil) {
        Authentication auth = autenticacao();
        String role = "ROLE_" + perfil.name();
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> role.equals(a.getAuthority()));
    }

    private static Authentication autenticacao() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth == null || !auth.isAuthenticated() ? null : auth;
    }
}
