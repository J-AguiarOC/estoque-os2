package com.estoque.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Roda ANTES do BasicAuthenticationFilter: se o par login+IP (ou o IP) estiver bloqueado,
 * responde 429 sem nem verificar a senha — o BCrypt não é executado para quem está bloqueado.
 * Não é @Component de propósito: só é registrado na cadeia do Spring Security (SecurityConfig).
 */
public class BloqueioLoginFilter extends OncePerRequestFilter {

    private final TentativasLogin tentativas;
    private final ObjectMapper json;

    public BloqueioLoginFilter(TentativasLogin tentativas, ObjectMapper json) {
        this.tentativas = tentativas;
        this.json = json;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Optional<Duration> bloqueio = loginBasic(request)
                .flatMap(login -> tentativas.bloqueio(login, request.getRemoteAddr()));
        if (bloqueio.isEmpty()) {
            chain.doFilter(request, response);
            return;
        }
        long segundos = Math.max(1, (bloqueio.get().toMillis() + 999) / 1000);
        Map<String, Object> problema = new LinkedHashMap<>();
        problema.put("type", "about:blank");
        problema.put("title", "Muitas tentativas de login");
        problema.put("status", HttpStatus.TOO_MANY_REQUESTS.value());
        problema.put("detail", "Muitas senhas incorretas. Tente novamente em %d segundo(s).".formatted(segundos));
        problema.put("instance", request.getRequestURI());

        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(segundos));
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        json.writeValue(response.getOutputStream(), problema);
    }

    /** Login do cabeçalho "Authorization: Basic ..."; vazio se ausente ou malformado. */
    private static Optional<String> loginBasic(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.regionMatches(true, 0, "Basic ", 0, 6)) {
            return Optional.empty();
        }
        try {
            String credenciais = new String(Base64.getDecoder().decode(header.substring(6).trim()),
                    StandardCharsets.UTF_8);
            int separador = credenciais.indexOf(':');
            return separador < 0 ? Optional.empty() : Optional.of(credenciais.substring(0, separador));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
