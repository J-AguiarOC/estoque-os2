package com.estoque.web;

import com.estoque.service.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** GET /api/me e o 401 que a interface web recebe (sem a janela de login nativa do navegador). */
class MeIntegrationTest extends IntegrationTestBase {

    private static final String XHR = "X-Requested-With";

    @Test
    void adminRecebeOsPropriosDados() throws Exception {
        mvc.perform(get("/api/me").with(httpBasic("admin", "admin123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.login").value("admin"))
                .andExpect(jsonPath("$.perfil").value("ADMIN"))
                .andExpect(jsonPath("$.nome").isNotEmpty())
                .andExpect(jsonPath("$.senhaHash").doesNotExist());
    }

    @Test
    void cadaPerfilRecebeOProprio() throws Exception {
        for (String perfil : new String[] {"CAIXA", "VENDAS", "ESTOQUE"}) {
            String login = perfil.toLowerCase() + "1";
            mvc.perform(post("/api/usuarios").with(httpBasic("admin", "admin123"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"login\":\"%s\",\"nome\":\"Operador %s\",\"senha\":\"Balcao2026x\",\"perfil\":\"%s\"}"
                                    .formatted(login, perfil, perfil)))
                    .andExpect(status().isCreated());

            mvc.perform(get("/api/me").with(httpBasic(login, "Balcao2026x")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.login").value(login))
                    .andExpect(jsonPath("$.nome").value("Operador " + perfil))
                    .andExpect(jsonPath("$.perfil").value(perfil));
        }
    }

    @Test
    void semLoginDa401ComDesafioBasicParaClientesComuns() throws Exception {
        mvc.perform(get("/api/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists(HttpHeaders.WWW_AUTHENTICATE));
    }

    /** A interface manda X-Requested-With; sem o desafio Basic, o navegador não abre a janela própria. */
    @Test
    void interfaceWebRecebe401SemDesafioBasic() throws Exception {
        mvc.perform(get("/api/me").header(XHR, "XMLHttpRequest"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist(HttpHeaders.WWW_AUTHENTICATE));
        mvc.perform(get("/api/me").header(XHR, "XMLHttpRequest").with(httpBasic("admin", "senhaErrada1")))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist(HttpHeaders.WWW_AUTHENTICATE));
    }
}
