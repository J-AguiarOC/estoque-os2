package com.estoque.config;

import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.context.ApplicationListener;

/**
 * Sem perfil ativo, a aplicação não sobe. Antes havia {@code dev} como padrão, e um jar iniciado em
 * produção sem SPRING_PROFILES_ACTIVE subia com H2 em memória e console H2 (auditoria #10).
 */
public final class PerfilObrigatorio implements ApplicationListener<ApplicationEnvironmentPreparedEvent> {

    public static void exigir(String[] perfisAtivos) {
        if (perfisAtivos.length == 0) {
            throw new IllegalStateException(
                    "Nenhum perfil ativo: defina SPRING_PROFILES_ACTIVE (dev ou prod) antes de iniciar a aplicação");
        }
    }

    @Override
    public void onApplicationEvent(ApplicationEnvironmentPreparedEvent event) {
        exigir(event.getEnvironment().getActiveProfiles());
    }
}
