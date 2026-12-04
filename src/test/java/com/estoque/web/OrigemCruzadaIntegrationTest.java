package com.estoque.web;

import com.estoque.service.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * CSRF (auditoria #11): com HTTP Basic o navegador pode reenviar a credencial sozinho. Escrita vinda de
 * outro site é recusada pelos cabeçalhos que o próprio navegador põe (Sec-Fetch-Site, Origin), que uma
 * página de outro site não consegue forjar. curl, scripts e a própria interface (mesma origem) passam.
 */
class OrigemCruzadaIntegrationTest extends IntegrationTestBase {

    private static final String SENHA_ADMIN = "admin123";

    private static MockHttpServletRequestBuilder criarCliente() {
        return post("/api/clientes").with(httpBasic("admin", SENHA_ADMIN))
                .contentType(MediaType.APPLICATION_JSON).content("{\"nome\":\"Fulano\"}");
    }

    @Test
    void escritaVindaDeOutroSiteDa403AntesDeConferirASenha() throws Exception {
        mvc.perform(criarCliente().header("Sec-Fetch-Site", "cross-site"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value(containsString("outro site")));
        mvc.perform(criarCliente().header("Sec-Fetch-Site", "same-site")).andExpect(status().isForbidden());
        // navegador antigo, sem Sec-Fetch-Site: a Origin de outro site também barra
        mvc.perform(criarCliente().header("Origin", "https://golpe.example")).andExpect(status().isForbidden());
        mvc.perform(criarCliente().header("Origin", "null")).andExpect(status().isForbidden());
    }

    @Test
    void mesmaOrigemCurlEScriptsPassam() throws Exception {
        mvc.perform(criarCliente().header("Sec-Fetch-Site", "same-origin")).andExpect(status().isCreated());
        mvc.perform(criarCliente()).andExpect(status().isCreated()); // curl: sem cabeçalhos de navegador
        mvc.perform(criarCliente().header("Origin", "http://localhost")).andExpect(status().isCreated());
        // o Sec-Fetch-Site vale mais que a Origin (proxy do Vite em dev muda o Host)
        mvc.perform(criarCliente().header("Sec-Fetch-Site", "same-origin").header("Origin", "http://localhost:5173"))
                .andExpect(status().isCreated());
    }

    @Test
    void leituraNaoEBarrada() throws Exception {
        mvc.perform(get("/api/clientes").with(httpBasic("admin", SENHA_ADMIN)).header("Sec-Fetch-Site", "cross-site"))
                .andExpect(status().isOk());
    }
}
