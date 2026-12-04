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
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * CSRF (auditoria #11). Com HTTP Basic o navegador pode reenviar sozinho uma credencial que guardou, então
 * o token de CSRF do Spring (pensado para sessão com cookie) é trocado por esta checagem, que vale para
 * qualquer escrita (fora GET, HEAD e OPTIONS):
 * <ul>
 *   <li>{@code Sec-Fetch-Site} {@code cross-site} ou {@code same-site} (outro subdomínio): 403;</li>
 *   <li>sem esse cabeçalho (navegador antigo), uma {@code Origin} de outro host (ou {@code null}): 403.</li>
 * </ul>
 * Os dois cabeçalhos são postos pelo navegador e uma página de outro site não consegue forjá-los. curl,
 * scripts e a própria interface (mesma origem) passam. Roda antes do BasicAuthenticationFilter: a senha
 * nem é conferida. Não é @Component: só entra na cadeia do Spring Security (SecurityConfig).
 */
public class OrigemCruzadaFilter extends OncePerRequestFilter {

    private static final Set<String> LEITURA = Set.of("GET", "HEAD", "OPTIONS");

    private final ObjectMapper json;

    public OrigemCruzadaFilter(ObjectMapper json) {
        this.json = json;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (LEITURA.contains(request.getMethod()) || !deOutroSite(request)) {
            chain.doFilter(request, response);
            return;
        }
        Map<String, Object> problema = new LinkedHashMap<>();
        problema.put("type", "about:blank");
        problema.put("title", "Forbidden");
        problema.put("status", HttpStatus.FORBIDDEN.value());
        problema.put("detail", "Pedido vindo de outro site recusado. Use o sistema pelo endereço dele.");
        problema.put("instance", request.getRequestURI());
        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        json.writeValue(response.getOutputStream(), problema);
    }

    static boolean deOutroSite(HttpServletRequest request) {
        String site = request.getHeader("Sec-Fetch-Site");
        if (site != null) {
            return site.equalsIgnoreCase("cross-site") || site.equalsIgnoreCase("same-site");
        }
        String origem = request.getHeader(HttpHeaders.ORIGIN);
        if (origem == null) {
            return false; // curl e scripts
        }
        return !host(request).equalsIgnoreCase(autoridade(origem));
    }

    /** O Host pedido (o Caddy o repassa como veio); sem ele, nome e porta do servidor. */
    private static String host(HttpServletRequest request) {
        String host = request.getHeader(HttpHeaders.HOST);
        if (host != null) {
            return host;
        }
        int porta = request.getServerPort();
        return porta == 80 || porta == 443 ? request.getServerName() : request.getServerName() + ":" + porta;
    }

    /** "https://loja.exemplo:8443" → "loja.exemplo:8443"; "null" ou inválida → "" (nunca casa com o Host). */
    private static String autoridade(String origem) {
        try {
            String a = URI.create(origem).getRawAuthority();
            return a == null ? "" : a;
        } catch (IllegalArgumentException e) {
            return "";
        }
    }
}
