package com.estoque.web;

import com.estoque.service.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Proteção contra força bruta no HTTP Basic (AUDITORIA #1).
 * Cada teste usa IPs próprios para não depender do estado deixado por outros.
 */
class BloqueioLoginIntegrationTest extends IntegrationTestBase {

    private static final String SENHA_CERTA = "admin123";

    private ResultActions login(String ip, String usuario, String senha) throws Exception {
        return mvc.perform(get("/api/produtos")
                .with(httpBasic(usuario, senha))
                .with(req -> {
                    req.setRemoteAddr(ip);
                    return req;
                }));
    }

    @Test
    void cincoSenhasErradasBloqueiamOParLoginIpMesmoComASenhaCerta() throws Exception {
        for (int i = 0; i < 5; i++) {
            login("10.0.0.1", "admin", "errada-" + i).andExpect(status().isUnauthorized());
        }

        login("10.0.0.1", "admin", SENHA_CERTA)
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.title").value("Muitas tentativas de login"));
    }

    @Test
    void bloqueioNaoAfetaOMesmoLoginVindoDeOutroIp() throws Exception {
        for (int i = 0; i < 5; i++) {
            login("10.0.0.2", "admin", "errada-" + i);
        }

        login("10.0.0.3", "admin", SENHA_CERTA).andExpect(status().isOk());
    }

    @Test
    void loginCertoZeraAsFalhasDoPar() throws Exception {
        for (int i = 0; i < 4; i++) {
            login("10.0.0.4", "admin", "errada-" + i);
        }
        login("10.0.0.4", "admin", SENHA_CERTA).andExpect(status().isOk());
        for (int i = 0; i < 4; i++) {
            login("10.0.0.4", "admin", "errada-" + i);
        }

        login("10.0.0.4", "admin", SENHA_CERTA).andExpect(status().isOk());
    }

    @Test
    void vinteFalhasDoMesmoIpEmLoginsVariadosBloqueiamOIp() throws Exception {
        for (int i = 0; i < 20; i++) {
            login("10.0.0.5", "usuario" + i, "errada").andExpect(status().isUnauthorized());
        }

        login("10.0.0.5", "admin", SENHA_CERTA).andExpect(status().isTooManyRequests());
    }

    @Test
    void loginComMaiusculasContaComoOMesmoLogin() throws Exception {
        for (int i = 0; i < 5; i++) {
            login("10.0.0.6", i % 2 == 0 ? "ADMIN" : " Admin ", "errada-" + i);
        }

        login("10.0.0.6", "admin", SENHA_CERTA).andExpect(status().isTooManyRequests());
    }
}
