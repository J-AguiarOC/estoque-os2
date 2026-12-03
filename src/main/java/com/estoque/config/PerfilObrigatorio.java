package com.estoque.config;

import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.context.ApplicationListener;

import java.util.Arrays;
import java.util.List;

/**
 * A aplicação só sobe com exatamente um dos perfis {@code dev} ou {@code prod}. Antes havia {@code dev} como
 * padrão, e um jar iniciado em produção sem SPRING_PROFILES_ACTIVE subia com H2 em memória e console H2
 * (auditoria #10). Um perfil digitado errado ("producao", "Prod") dá no mesmo: nenhum dos dois documentos do
 * application.yml vale, não há datasource e o Spring sobe um H2 em memória.
 */
public final class PerfilObrigatorio implements ApplicationListener<ApplicationEnvironmentPreparedEvent> {

    private static final List<String> PERFIS = List.of("dev", "prod");

    public static void exigir(String[] perfisAtivos) {
        long conhecidos = Arrays.stream(perfisAtivos).filter(PERFIS::contains).count();
        if (conhecidos != 1) {
            throw new IllegalStateException(("Perfis ativos %s: defina SPRING_PROFILES_ACTIVE com um, e só um, "
                    + "de dev ou prod antes de iniciar a aplicação").formatted(Arrays.toString(perfisAtivos)));
        }
    }

    @Override
    public void onApplicationEvent(ApplicationEnvironmentPreparedEvent event) {
        exigir(event.getEnvironment().getActiveProfiles());
    }
}
