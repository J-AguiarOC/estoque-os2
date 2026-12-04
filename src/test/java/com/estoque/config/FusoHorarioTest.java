package com.estoque.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.time.DateTimeException;
import java.util.TimeZone;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** O dia do caixa e dos relatórios é o da loja, não o da máquina onde o jar roda (pendência da etapa 7). */
class FusoHorarioTest {

    private final TimeZone original = TimeZone.getDefault();

    @AfterEach
    void restaurar() {
        TimeZone.setDefault(original);
    }

    @Test
    void semConfiguracaoUsaOHorarioDeBrasilia() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        FusoHorario.aplicar(new MockEnvironment());
        assertThat(TimeZone.getDefault().getID()).isEqualTo("America/Sao_Paulo");
    }

    @Test
    void appFusoTrocaOFuso() {
        FusoHorario.aplicar(new MockEnvironment().withProperty("app.fuso", "America/Manaus"));
        assertThat(TimeZone.getDefault().getID()).isEqualTo("America/Manaus");
    }

    @Test
    void fusoDigitadoErradoNaoSobe() {
        // TimeZone.getTimeZone("Brasilia") cairia em GMT sem avisar
        assertThatThrownBy(() -> FusoHorario.aplicar(new MockEnvironment().withProperty("app.fuso", "Brasilia")))
                .isInstanceOf(DateTimeException.class);
    }
}
