package com.estoque.web;

import com.estoque.service.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Senha forte na criação e na redefinição de usuários. */
class UsuarioIntegrationTest extends IntegrationTestBase {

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
