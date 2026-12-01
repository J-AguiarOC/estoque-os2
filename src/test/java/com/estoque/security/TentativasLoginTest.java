package com.estoque.security;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class TentativasLoginTest {

    /** Relógio que o teste avança manualmente. */
    private static final class RelogioManual extends Clock {
        private Instant agora = Instant.parse("2026-12-01T12:00:00Z");

        void avancar(Duration d) {
            agora = agora.plus(d);
        }

        @Override public Instant instant() { return agora; }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
    }

    private final RelogioManual relogio = new RelogioManual();
    private final TentativasLogin tentativas = new TentativasLogin(3, 10, Duration.ofMinutes(15), relogio);

    private void falhar(int vezes, String login, String ip) {
        for (int i = 0; i < vezes; i++) {
            tentativas.registrarFalha(login, ip);
        }
    }

    @Test
    void bloqueiaNoLimiteEInformaOTempoRestante() {
        falhar(2, "admin", "1.1.1.1");
        assertThat(tentativas.bloqueio("admin", "1.1.1.1")).isEmpty();

        falhar(1, "admin", "1.1.1.1");
        relogio.avancar(Duration.ofMinutes(5));

        assertThat(tentativas.bloqueio("admin", "1.1.1.1")).contains(Duration.ofMinutes(10));
    }

    @Test
    void bloqueioExpiraDepoisDaJanela() {
        falhar(3, "admin", "1.1.1.1");
        relogio.avancar(Duration.ofMinutes(15));

        assertThat(tentativas.bloqueio("admin", "1.1.1.1")).isEmpty();
    }

    @Test
    void falhasEspalhadasAlemDaJanelaNaoSeAcumulam() {
        falhar(2, "admin", "1.1.1.1");
        relogio.avancar(Duration.ofMinutes(16));
        falhar(1, "admin", "1.1.1.1");

        assertThat(tentativas.bloqueio("admin", "1.1.1.1")).isEmpty();
    }

    @Test
    void sucessoZeraOParMasNaoOContadorDoIp() {
        for (int i = 0; i < 9; i++) {
            tentativas.registrarFalha("conta-" + (i % 2), "2.2.2.2"); // 9 falhas no IP, nenhum par com 3
            tentativas.registrarSucesso("conta-" + (i % 2), "2.2.2.2");
        }
        assertThat(tentativas.bloqueio("outra", "2.2.2.2")).isEmpty();

        tentativas.registrarFalha("conta-0", "2.2.2.2"); // 10ª falha do IP

        assertThat(tentativas.bloqueio("qualquer", "2.2.2.2")).isPresent();
    }

    @Test
    void loginEhNormalizado() {
        falhar(3, " ADMIN ", "1.1.1.1");
        assertThat(tentativas.bloqueio("admin", "1.1.1.1")).isPresent();
    }
}
