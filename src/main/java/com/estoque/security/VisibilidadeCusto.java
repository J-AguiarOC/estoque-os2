package com.estoque.security;

import com.estoque.model.Perfil;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Set;
import java.util.stream.Collectors;

/**
 * Quem pode ver preço de custo. Lista BRANCA: qualquer perfil fora dela (VENDAS, CAIXA e qualquer outro novo)
 * não recebe os campos marcados com {@link com.estoque.dto.Custo} — falha fechada.
 */
public final class VisibilidadeCusto {

    public static final Set<Perfil> PERFIS_QUE_VEEM_CUSTO = Set.of(Perfil.ADMIN, Perfil.ESTOQUE);

    private static final Set<String> AUTHORITIES = PERFIS_QUE_VEEM_CUSTO.stream()
            .map(p -> "ROLE_" + p.name())
            .collect(Collectors.toUnmodifiableSet());

    private VisibilidadeCusto() {
    }

    public static boolean podeVer() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            return false;
        }
        return auth.getAuthorities().stream().map(GrantedAuthority::getAuthority).anyMatch(AUTHORITIES::contains);
    }
}
