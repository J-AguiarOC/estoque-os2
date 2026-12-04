package com.estoque.web;

import com.estoque.service.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Cadastro de usuários: senha forte, login único, edição, último ADMIN e trilha na auditoria. */
class UsuarioIntegrationTest extends IntegrationTestBase {

    private static final org.springframework.test.web.servlet.request.RequestPostProcessor ADMIN =
            httpBasic("admin", "admin123");

    private long criarComPerfil(String login, String perfil) throws Exception {
        String corpo = mvc.perform(post("/api/usuarios").with(ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"login":"%s","nome":"Teste","senha":"Balcao2026x","perfil":"%s"}""".formatted(login, perfil)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return Long.parseLong(corpo.replaceAll(".*\"id\":(\\d+).*", "$1"));
    }

    private long idDoAdmin() {
        return jdbc.queryForObject("SELECT id FROM usuarios WHERE login = 'admin'", Long.class);
    }

    private ResultActions ativar(long id, boolean ativo, String login, String senha) throws Exception {
        return mvc.perform(patch("/api/usuarios/{id}/status", id).with(httpBasic(login, senha))
                .contentType(MediaType.APPLICATION_JSON).content("{\"ativo\":" + ativo + "}"));
    }

    private ResultActions editar(long id, String nome, String perfil, String login, String senha) throws Exception {
        return mvc.perform(put("/api/usuarios/{id}", id).with(httpBasic(login, senha))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\":\"%s\",\"perfil\":\"%s\"}".formatted(nome, perfil)));
    }

    private ResultActions auditoriaDoUsuario(long id) throws Exception {
        return mvc.perform(get("/api/auditoria").with(ADMIN).param("entidade", "USUARIO")
                .param("entidadeId", String.valueOf(id)));
    }

    @Test
    void loginRepetidoDa409MesmoComMaiusculas() throws Exception {
        criarComPerfil("joao", "VENDAS");
        criar("JOAO", "Balcao2026x").andExpect(status().isConflict());
    }

    @Test
    void loginGravadoEmMinusculas() throws Exception {
        criar("Maria.Silva", "Balcao2026x").andExpect(status().isCreated())
                .andExpect(jsonPath("$.login").value("maria.silva"));
    }

    @Test
    void editarTrocaNomeEPerfilERegistraNaAuditoria() throws Exception {
        long id = criarComPerfil("joao", "VENDAS");

        editar(id, "João Pereira", "CAIXA", "admin", "admin123")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("João Pereira"))
                .andExpect(jsonPath("$.perfil").value("CAIXA"))
                .andExpect(jsonPath("$.login").value("joao"));

        auditoriaDoUsuario(id)
                .andExpect(jsonPath("$.content.length()").value(3)) // criação + nome + perfil
                .andExpect(jsonPath("$.content[?(@.campo == 'perfil' && @.acao == 'ALTERACAO_USUARIO')].valorNovo")
                        .value("CAIXA"))
                .andExpect(jsonPath("$.content[?(@.acao == 'CRIACAO_USUARIO')].usuario").value("admin"));
        // o novo perfil vale na próxima requisição: o CAIXA não acessa OS
        mvc.perform(get("/api/ordens-servico").with(httpBasic("joao", "Balcao2026x"))).andExpect(status().isForbidden());
    }

    /**
     * AUDITORIA #17: dois ADMINs se tiram do perfil (ou se desativam) ao mesmo tempo. Sem a trava, os dois
     * contariam 2 ADMINs ativos e o sistema ficaria sem nenhum. Com ela, um passa e o outro recebe 422.
     */
    @Test
    void acoesCruzadasSimultaneasDeixamUmAdminAtivo() throws Exception {
        for (boolean rebaixar : new boolean[] {false, true}) {
            jdbc.execute("DELETE FROM usuarios WHERE login <> 'admin'");
            long chefe = criarComPerfil("chefe", "ADMIN");
            long admin = idDoAdmin();

            java.util.concurrent.CountDownLatch largada = new java.util.concurrent.CountDownLatch(1);
            java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(2);
            try {
                java.util.concurrent.Future<Integer> a = pool.submit(() -> {
                    largada.await();
                    return (rebaixar ? editar(chefe, "Chefe", "VENDAS", "admin", "admin123")
                            : ativar(chefe, false, "admin", "admin123")).andReturn().getResponse().getStatus();
                });
                java.util.concurrent.Future<Integer> b = pool.submit(() -> {
                    largada.await();
                    return (rebaixar ? editar(admin, "Administrador", "VENDAS", "chefe", "Balcao2026x")
                            : ativar(admin, false, "chefe", "Balcao2026x")).andReturn().getResponse().getStatus();
                });
                largada.countDown();
                org.assertj.core.api.Assertions.assertThat(java.util.List.of(
                                a.get(30, java.util.concurrent.TimeUnit.SECONDS),
                                b.get(30, java.util.concurrent.TimeUnit.SECONDS)))
                        .containsExactlyInAnyOrder(200, 422);
            } finally {
                pool.shutdownNow();
            }
            org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject(
                    "SELECT COUNT(*) FROM usuarios WHERE perfil = 'ADMIN' AND ativo = TRUE", Integer.class))
                    .isEqualTo(1);
            jdbc.execute("UPDATE usuarios SET perfil = 'ADMIN', ativo = TRUE WHERE login = 'admin'");
        }
    }

    /**
     * Troca de senha (lenta: BCrypt) ao mesmo tempo que a troca de perfil. Sem travar a linha do usuário, a
     * transação da senha gravaria por cima o perfil antigo, que ela leu antes. Com a trava, as duas valem.
     */
    @Test
    void trocaDeSenhaSimultaneaNaoDesfazATrocaDePerfil() throws Exception {
        for (int rodada = 0; rodada < 3; rodada++) {
            jdbc.execute("DELETE FROM usuarios WHERE login <> 'admin'");
            long id = criarComPerfil("joao", "VENDAS");
            java.util.concurrent.CountDownLatch largada = new java.util.concurrent.CountDownLatch(1);
            java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(2);
            try {
                java.util.concurrent.Future<Integer> senha = pool.submit(() -> {
                    largada.await();
                    return mvc.perform(put("/api/usuarios/{id}/senha", id).with(ADMIN)
                                    .contentType(MediaType.APPLICATION_JSON).content("{\"senha\":\"Outra2026Senha\"}"))
                            .andReturn().getResponse().getStatus();
                });
                java.util.concurrent.Future<Integer> perfil = pool.submit(() -> {
                    largada.await();
                    Thread.sleep(20); // a senha lê primeiro e fica no BCrypt
                    return editar(id, "João", "CAIXA", "admin", "admin123").andReturn().getResponse().getStatus();
                });
                largada.countDown();
                org.assertj.core.api.Assertions.assertThat(senha.get(30, java.util.concurrent.TimeUnit.SECONDS)).isEqualTo(204);
                org.assertj.core.api.Assertions.assertThat(perfil.get(30, java.util.concurrent.TimeUnit.SECONDS)).isEqualTo(200);
            } finally {
                pool.shutdownNow();
            }
            org.assertj.core.api.Assertions.assertThat(
                    jdbc.queryForObject("SELECT perfil FROM usuarios WHERE id = ?", String.class, id)).isEqualTo("CAIXA");
            mvc.perform(get("/api/me").with(httpBasic("joao", "Outra2026Senha"))).andExpect(status().isOk());
        }
    }

    @Test
    void adminNaoSeDesativaNemSeRebaixa() throws Exception {
        criarComPerfil("chefe", "ADMIN"); // não é o último, e mesmo assim é recusado
        ativar(idDoAdmin(), false, "admin", "admin123")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail", containsString("próprio")));
        editar(idDoAdmin(), "Administrador", "VENDAS", "admin", "admin123")
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void usuarioDesativadoRecebe401EReativadoVolta() throws Exception {
        long id = criarComPerfil("joao", "VENDAS");
        mvc.perform(get("/api/produtos").with(httpBasic("joao", "Balcao2026x"))).andExpect(status().isOk());

        ativar(id, false, "admin", "admin123").andExpect(status().isOk()).andExpect(jsonPath("$.ativo").value(false));
        mvc.perform(get("/api/produtos").with(httpBasic("joao", "Balcao2026x"))).andExpect(status().isUnauthorized());

        ativar(id, true, "admin", "admin123").andExpect(status().isOk());
        mvc.perform(get("/api/produtos").with(httpBasic("joao", "Balcao2026x"))).andExpect(status().isOk());
        auditoriaDoUsuario(id)
                .andExpect(jsonPath("$.content[?(@.acao == 'STATUS_USUARIO')]", org.hamcrest.Matchers.hasSize(2)));
    }

    @Test
    void redefinicaoDeSenhaFicaNaAuditoriaSemASenha() throws Exception {
        long id = criarComPerfil("joao", "VENDAS");
        mvc.perform(put("/api/usuarios/{id}/senha", id).with(ADMIN)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"senha\":\"Outra2026Senha\"}"))
                .andExpect(status().isNoContent());

        String corpo = auditoriaDoUsuario(id).andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(corpo)
                .contains("REDEFINICAO_SENHA")
                .doesNotContain("Outra2026Senha")
                .doesNotContain("$2a$");
    }

    @Test
    void editarComNomeVazioDa400() throws Exception {
        long id = criarComPerfil("joao", "VENDAS");
        editar(id, " ", "VENDAS", "admin", "admin123").andExpect(status().isBadRequest());
    }

    private ResultActions criar(String login, String senha) throws Exception {
        return mvc.perform(post("/api/usuarios").with(httpBasic("admin", "admin123"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"login":"%s","nome":"Teste","senha":"%s","perfil":"VENDAS"}""".formatted(login, senha)));
    }

    @Test
    void senhaFracaNaCriacaoRetorna400ComAsRegrasVioladas() throws Exception {
        criar("joao", "12345678")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.senha", containsString("mínimo de 10 caracteres")))
                .andExpect(jsonPath("$.erros.senha", containsString("pelo menos uma letra maiúscula")));
    }

    @Test
    void senhaComumRetorna400() throws Exception {
        criar("joao", "Admin12345")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.senha", containsString("senha muito comum")));
    }

    @Test
    void senhaComOLoginRetorna400() throws Exception {
        criar("joao", "Joao2026Balcao")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.senha", containsString("não pode conter o login")));
    }

    @Test
    void senhaAcimaDe72BytesRetorna400EmVezDe500() throws Exception {
        criar("joao", "Á1" + "ã".repeat(35))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.senha", containsString("72 bytes")));
    }

    @Test
    void senhaForteCriaOUsuarioQueConsegueEntrar() throws Exception {
        criar("joao", "Balcao2026x").andExpect(status().isCreated());

        mvc.perform(get("/api/produtos").with(httpBasic("joao", "Balcao2026x"))).andExpect(status().isOk());
    }

    @Test
    void redefinirComSenhaFracaRetorna400EMantemASenhaAntiga() throws Exception {
        String corpo = criar("joao", "Balcao2026x").andReturn().getResponse().getContentAsString();
        long id = Long.parseLong(corpo.replaceAll(".*\"id\":(\\d+).*", "$1"));

        mvc.perform(put("/api/usuarios/{id}/senha", id).with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"senha\":\"fraca\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/usuarios/{id}/senha", id).with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"senha\":\"Joao2026Nova\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.senha", containsString("não pode conter o login")));

        mvc.perform(get("/api/produtos").with(httpBasic("joao", "Balcao2026x"))).andExpect(status().isOk());
    }

    @Test
    void redefinirComSenhaForteTrocaASenha() throws Exception {
        String corpo = criar("joao", "Balcao2026x").andReturn().getResponse().getContentAsString();
        long id = Long.parseLong(corpo.replaceAll(".*\"id\":(\\d+).*", "$1"));

        mvc.perform(put("/api/usuarios/{id}/senha", id).with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"senha\":\"Outra2026Senha\"}"))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/produtos").with(httpBasic("joao", "Outra2026Senha"))).andExpect(status().isOk());
    }
}
