package com.estoque.config;

import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.env.Environment;

import java.time.ZoneId;
import java.util.TimeZone;

/**
 * Fuso da aplicação: {@code app.fuso} (variável {@code APP_FUSO}), padrão {@value #PADRAO}. As datas são
 * {@code LocalDateTime} sem fuso; o dia do caixa, das vendas e dos relatórios sai do fuso da JVM, que fora do
 * Docker era o da máquina. Aplicado antes de qualquer bean, ao preparar o ambiente; os testes rodam sem ele
 * (o listener é registrado no {@code main}, como o {@link PerfilObrigatorio}). Fuso inexistente não sobe.
 */
public final class FusoHorario implements ApplicationListener<ApplicationEnvironmentPreparedEvent> {

    static final String PADRAO = "America/Sao_Paulo";

    static void aplicar(Environment ambiente) {
        ZoneId fuso = ZoneId.of(ambiente.getProperty("app.fuso", PADRAO));
        TimeZone.setDefault(TimeZone.getTimeZone(fuso));
    }

    @Override
    public void onApplicationEvent(ApplicationEnvironmentPreparedEvent event) {
        aplicar(event.getEnvironment());
    }
}
