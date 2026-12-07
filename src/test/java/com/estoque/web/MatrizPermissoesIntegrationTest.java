package com.estoque.web;

import com.estoque.model.Perfil;
import com.estoque.model.Usuario;
import com.estoque.repository.UsuarioRepository;
import com.estoque.service.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static com.estoque.model.Perfil.ADMIN;
import static com.estoque.model.Perfil.CAIXA;
import static com.estoque.model.Perfil.ESTOQUE;
import static com.estoque.model.Perfil.VENDAS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/**
 * AUDITORIA #7: matriz perfil × rota × método com usuários reais (HTTP Basic, passando pelo
 * UsuarioDetailsService), escrita a partir das regras do projeto e não copiada do SecurityConfig. Toda rota
 * de todo controller está aqui. Proibido = 403; permitido = qualquer coisa menos 401 e 403 (ids inexistentes
 * e corpo vazio: as chamadas permitidas dão 400/404/422 e não mudam nada).
 */
class MatrizPermissoesIntegrationTest extends IntegrationTestBase {

    private static final String SENHA = "Matriz2026x";
    private static final Set<Perfil> TODOS = EnumSet.allOf(Perfil.class);
    private static final Set<Perfil> PDV = EnumSet.of(ADMIN, VENDAS, CAIXA);
    private static final Set<Perfil> SO_ADMIN = EnumSet.of(ADMIN);
    private static final Set<Perfil> ESTOQUISTAS = EnumSet.of(ADMIN, ESTOQUE);
    private static final Set<Perfil> OFICINA = EnumSet.of(ADMIN, VENDAS);
    private static final Set<Perfil> VEEM_OS = EnumSet.of(ADMIN, ESTOQUE, VENDAS);

    @Autowired UsuarioRepository usuarios;
    @Autowired PasswordEncoder encoder;
    @Autowired @org.springframework.beans.factory.annotation.Qualifier("requestMappingHandlerMapping")
    RequestMappingHandlerMapping handlerMapping;

    private record Rota(String metodo, String caminho, Set<Perfil> permitidos) {
        @Override
        public String toString() {
            return metodo + " " + caminho;
        }
    }

    private static final List<Rota> ROTAS = List.of(
            new Rota("GET", "/api/me", TODOS),
            // usuários e auditoria: só o ADMIN
            new Rota("POST", "/api/usuarios", SO_ADMIN),
            new Rota("GET", "/api/usuarios", SO_ADMIN),
            new Rota("PUT", "/api/usuarios/999999", SO_ADMIN),
            new Rota("PATCH", "/api/usuarios/999999/status", SO_ADMIN),
            new Rota("PUT", "/api/usuarios/999999/senha", SO_ADMIN),
            new Rota("GET", "/api/auditoria", SO_ADMIN),
            // caixa: o PDV inteiro, sem o ESTOQUE
            new Rota("POST", "/api/caixas/abrir", PDV),
            new Rota("POST", "/api/caixas/999999/sangria", PDV),
            new Rota("POST", "/api/caixas/999999/suprimento", PDV),
            new Rota("POST", "/api/caixas/999999/fechar", PDV),
            new Rota("GET", "/api/caixas/atual", PDV),
            new Rota("GET", "/api/caixas/999999", PDV),
            new Rota("GET", "/api/caixas/999999/comprovante", PDV),
            new Rota("GET", "/api/caixas", PDV),
            // vendas: cancelar e devolver só o ADMIN
            new Rota("POST", "/api/vendas", PDV),
            new Rota("GET", "/api/vendas", PDV),
            new Rota("GET", "/api/vendas/999999", PDV),
            new Rota("GET", "/api/vendas/999999/comprovante", PDV),
            new Rota("POST", "/api/vendas/999999/cancelar", SO_ADMIN),
            new Rota("POST", "/api/vendas/999999/devolucoes", SO_ADMIN),
            // clientes (LGPD): ESTOQUE fora; o balcão busca e cadastra; alterar ADMIN e VENDAS; inativar ADMIN
            new Rota("POST", "/api/clientes", PDV),
            new Rota("GET", "/api/clientes?q=abc", PDV),
            new Rota("GET", "/api/clientes/999999", PDV),
            new Rota("PUT", "/api/clientes/999999", OFICINA),
            new Rota("DELETE", "/api/clientes/999999", SO_ADMIN),
            new Rota("POST", "/api/clientes/999999/reativar", SO_ADMIN),
            // relatórios de estoque: baixo estoque também para VENDAS; valor e curva ABC (e CSV) só estoque
            new Rota("GET", "/api/relatorios/baixo-estoque", VEEM_OS),
            new Rota("GET", "/api/relatorios/estoque/valor", ESTOQUISTAS),
            new Rota("GET", "/api/relatorios/estoque/valor/csv", ESTOQUISTAS),
            new Rota("GET", "/api/relatorios/curva-abc", ESTOQUISTAS),
            new Rota("GET", "/api/relatorios/curva-abc/csv", ESTOQUISTAS),
            // relatórios de vendas: PDV (o CAIXA só vê os próprios dados, conferido no serviço)
            new Rota("GET", "/api/relatorios/vendas/periodo", PDV),
            new Rota("GET", "/api/relatorios/vendas/periodo/csv", PDV),
            new Rota("GET", "/api/relatorios/vendas/formas", PDV),
            new Rota("GET", "/api/relatorios/vendas/formas/csv", PDV),
            new Rota("GET", "/api/relatorios/vendas/operadores", PDV),
            new Rota("GET", "/api/relatorios/vendas/operadores/csv", PDV),
            new Rota("GET", "/api/relatorios/vendas/produtos", PDV),
            new Rota("GET", "/api/relatorios/vendas/produtos/csv", PDV),
            new Rota("GET", "/api/relatorios/vendas/devolucoes", PDV),
            new Rota("GET", "/api/relatorios/vendas/devolucoes/csv", PDV),
            new Rota("GET", "/api/relatorios/vendas/caixas", PDV),
            new Rota("GET", "/api/relatorios/vendas/caixas/csv", PDV),
            // produtos: todos consultam; cadastro e movimentação só estoque
            new Rota("GET", "/api/produtos", TODOS),
            new Rota("GET", "/api/produtos/codigo/7890000000000", TODOS),
            new Rota("GET", "/api/produtos/999999", TODOS),
            new Rota("GET", "/api/produtos/999999/movimentacoes", TODOS),
            new Rota("POST", "/api/produtos", ESTOQUISTAS),
            new Rota("PUT", "/api/produtos/999999", ESTOQUISTAS),
            new Rota("DELETE", "/api/produtos/999999", ESTOQUISTAS),
            new Rota("POST", "/api/produtos/999999/reativar", ESTOQUISTAS),
            new Rota("POST", "/api/produtos/999999/movimentacoes", ESTOQUISTAS),
            new Rota("POST", "/api/produtos/importacao", ESTOQUISTAS),
            // ordens de serviço: ESTOQUE consulta e finaliza (baixa as peças), mas não cria nem altera
            new Rota("GET", "/api/ordens-servico", VEEM_OS),
            new Rota("GET", "/api/ordens-servico/999999", VEEM_OS),
            new Rota("GET", "/api/ordens-servico/999999/comprovante", VEEM_OS),
            new Rota("PATCH", "/api/ordens-servico/999999/finalizar", VEEM_OS),
            new Rota("POST", "/api/ordens-servico", OFICINA),
            new Rota("PUT", "/api/ordens-servico/999999", OFICINA),
            new Rota("PATCH", "/api/ordens-servico/999999/iniciar", OFICINA),
            new Rota("PATCH", "/api/ordens-servico/999999/aguardar-pecas", OFICINA),
            new Rota("PATCH", "/api/ordens-servico/999999/cancelar", OFICINA));

    private Map<Perfil, RequestPostProcessor> usuariosPorPerfil() {
        String hash = encoder.encode(SENHA);
        usuarios.save(new Usuario("m_estoque", "Estoque", hash, ESTOQUE));
        usuarios.save(new Usuario("m_vendas", "Vendas", hash, VENDAS));
        usuarios.save(new Usuario("m_caixa", "Caixa", hash, CAIXA));
        return Map.of(ADMIN, httpBasic("admin", "admin123"), ESTOQUE, httpBasic("m_estoque", SENHA),
                VENDAS, httpBasic("m_vendas", SENHA), CAIXA, httpBasic("m_caixa", SENHA));
    }

    private int status(Rota rota, RequestPostProcessor quem) throws Exception {
        MockHttpServletRequestBuilder req = request(HttpMethod.valueOf(rota.metodo()), rota.caminho());
        if (quem != null) {
            req.with(quem);
        }
        if (!rota.metodo().equals("GET") && !rota.metodo().equals("DELETE")) {
            req.contentType(MediaType.APPLICATION_JSON).content("{}");
        }
        return mvc.perform(req).andReturn().getResponse().getStatus();
    }

    @Test
    void cadaPerfilAcessaSoOQueDeve() throws Exception {
        Map<Perfil, RequestPostProcessor> quem = usuariosPorPerfil();
        List<String> erros = new ArrayList<>();
        for (Rota rota : ROTAS) {
            for (Perfil perfil : Perfil.values()) {
                int status = status(rota, quem.get(perfil));
                boolean permitido = rota.permitidos().contains(perfil);
                if (permitido && (status == 401 || status == 403)) {
                    erros.add("%s deveria acessar %s, recebeu %d".formatted(perfil, rota, status));
                } else if (!permitido && status != 403) {
                    erros.add("%s não deveria acessar %s, recebeu %d".formatted(perfil, rota, status));
                }
            }
        }
        assertThat(erros).isEmpty();
    }

    /** Rota nova em controller sem linha na matriz faz este teste falhar: a matriz não fica para trás. */
    @Test
    void todaRotaDaApiEstaNaMatriz() {
        Set<String> registradas = new TreeSet<>();
        handlerMapping.getHandlerMethods().keySet().forEach(info -> info.getPathPatternsCondition().getPatternValues()
                .stream().filter(p -> p.startsWith("/api/"))
                .forEach(p -> info.getMethodsCondition().getMethods()
                        .forEach(m -> registradas.add(m.name() + " " + p.replaceAll("\\{[^}]+}", "{}")))));
        Set<String> naMatriz = new TreeSet<>();
        for (Rota r : ROTAS) {
            naMatriz.add(r.metodo() + " " + r.caminho().replaceAll("\\?.*", "")
                    .replace("999999", "{}").replace("7890000000000", "{}"));
        }
        assertThat(naMatriz).isEqualTo(registradas);
    }

    @Test
    void semLoginTodaRotaDaApiDa401() throws Exception {
        List<String> erros = new ArrayList<>();
        for (Rota rota : ROTAS) {
            int status = status(rota, null);
            if (status != 401) {
                erros.add("%s sem login: %d".formatted(rota, status));
            }
        }
        assertThat(erros).isEmpty();
    }

    /** Usuário desativado não entra, mesmo com a senha certa (passa pelo UsuarioDetailsService). */
    @Test
    void usuarioInativoRecebe401() throws Exception {
        Usuario u = new Usuario("m_inativo", "Inativo", encoder.encode(SENHA), ADMIN);
        u.definirAtivo(false);
        usuarios.save(u);
        assertThat(status(new Rota("GET", "/api/me", TODOS), httpBasic("m_inativo", SENHA))).isEqualTo(401);
        assertThat(status(new Rota("GET", "/api/usuarios", SO_ADMIN), httpBasic("m_inativo", SENHA))).isEqualTo(401);
    }
}
