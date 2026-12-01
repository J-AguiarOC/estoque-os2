package com.estoque.security;

import com.estoque.service.UsuarioService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.event.AuthenticationFailureBadCredentialsEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.WebAuthenticationDetails;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Contador de senhas erradas, em memória (uma instância do app; zera ao reiniciar).
 * Bloqueia o par login+IP após N falhas e o IP inteiro após M falhas (em quaisquer logins),
 * durante a janela configurada. Login correto zera só o par (não o IP, senão o atacante
 * "limparia" o contador do IP intercalando uma conta própria).
 */
@Component
public class TentativasLogin {

    /** Acima disso, entradas vencidas são descartadas (evita crescer sem limite com logins aleatórios). */
    private static final int LIMPEZA_ACIMA_DE = 10_000;

    private final int maxFalhasPorLogin;
    private final int maxFalhasPorIp;
    private final Duration janela;
    private final Clock clock;

    private final Map<String, Contador> porLoginIp = new ConcurrentHashMap<>();
    private final Map<String, Contador> porIp = new ConcurrentHashMap<>();

    @Autowired
    public TentativasLogin(@Value("${app.seguranca.login.max-falhas-por-login:5}") int maxFalhasPorLogin,
                           @Value("${app.seguranca.login.max-falhas-por-ip:20}") int maxFalhasPorIp,
                           @Value("${app.seguranca.login.bloqueio:15m}") Duration janela) {
        this(maxFalhasPorLogin, maxFalhasPorIp, janela, Clock.systemUTC());
    }

    TentativasLogin(int maxFalhasPorLogin, int maxFalhasPorIp, Duration janela, Clock clock) {
        this.maxFalhasPorLogin = maxFalhasPorLogin;
        this.maxFalhasPorIp = maxFalhasPorIp;
        this.janela = janela;
        this.clock = clock;
    }

    /** Tempo restante de bloqueio para este login vindo deste IP, se houver. */
    public Optional<Duration> bloqueio(String login, String ip) {
        Instant agora = clock.instant();
        Instant ate = maisTarde(
                bloqueadoAte(porLoginIp.get(chave(login, ip)), agora),
                bloqueadoAte(porIp.get(ip), agora));
        return Optional.ofNullable(ate).map(a -> Duration.between(agora, a));
    }

    public void registrarFalha(String login, String ip) {
        Instant agora = clock.instant();
        incrementar(porLoginIp, chave(login, ip), maxFalhasPorLogin, agora);
        incrementar(porIp, ip, maxFalhasPorIp, agora);
        if (porLoginIp.size() > LIMPEZA_ACIMA_DE || porIp.size() > LIMPEZA_ACIMA_DE) {
            porLoginIp.values().removeIf(c -> c.vencido(agora, janela));
            porIp.values().removeIf(c -> c.vencido(agora, janela));
        }
    }

    public void registrarSucesso(String login, String ip) {
        porLoginIp.remove(chave(login, ip));
    }

    /** Para os testes de integração, que compartilham o mesmo contexto. */
    public void limpar() {
        porLoginIp.clear();
        porIp.clear();
    }

    @EventListener
    void aoFalhar(AuthenticationFailureBadCredentialsEvent evento) {
        origem(evento.getAuthentication()).ifPresent(o -> registrarFalha(o.login(), o.ip()));
    }

    @EventListener
    void aoAutenticar(AuthenticationSuccessEvent evento) {
        origem(evento.getAuthentication()).ifPresent(o -> registrarSucesso(o.login(), o.ip()));
    }

    private record Origem(String login, String ip) {
    }

    private static Optional<Origem> origem(Authentication auth) {
        if (auth.getDetails() instanceof WebAuthenticationDetails d && d.getRemoteAddress() != null) {
            return Optional.of(new Origem(auth.getName(), d.getRemoteAddress()));
        }
        return Optional.empty();
    }

    private static String chave(String login, String ip) {
        return UsuarioService.normalizarLogin(login) + "|" + ip;
    }

    private void incrementar(Map<String, Contador> mapa, String chave, int max, Instant agora) {
        mapa.compute(chave, (k, atual) -> {
            Contador c = (atual == null || atual.vencido(agora, janela)) ? new Contador(agora) : atual;
            c.falhas++;
            if (c.falhas >= max) {
                c.bloqueadoAte = agora.plus(janela);
            }
            return c;
        });
    }

    private static Instant bloqueadoAte(Contador c, Instant agora) {
        if (c == null) {
            return null;
        }
        Instant ate = c.bloqueadoAte;
        return ate != null && agora.isBefore(ate) ? ate : null;
    }

    private static Instant maisTarde(Instant a, Instant b) {
        if (a == null) {
            return b;
        }
        return b == null || a.isAfter(b) ? a : b;
    }

    /** Mutável, mas só alterado dentro de ConcurrentHashMap.compute (atômico por chave). */
    private static final class Contador {
        private final Instant inicio;
        private int falhas;
        private volatile Instant bloqueadoAte;

        Contador(Instant inicio) {
            this.inicio = inicio;
        }

        /** A janela de contagem acabou e não há bloqueio vigente. */
        boolean vencido(Instant agora, Duration janela) {
            Instant ate = bloqueadoAte;
            return !agora.isBefore(inicio.plus(janela)) && (ate == null || !agora.isBefore(ate));
        }
    }
}
