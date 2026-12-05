package com.estoque.web;

import com.estoque.service.IntegrationTestBase;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Listas com filtro de data opcional (OS, vendas, auditoria): data absurda dá 400 no campo, não 500 no
 * {@code plusDays(1)} nem erro do banco (mesma regra dos relatórios, AUDITORIA #48).
 */
class FiltroDatasIntegrationTest extends IntegrationTestBase {

    private static final RequestPostProcessor ADMIN = httpBasic("admin", "admin123");

    @ParameterizedTest
    @ValueSource(strings = {"/api/ordens-servico", "/api/vendas", "/api/auditoria"})
    void dataForaDoIntervaloDa400NoCampo(String rota) throws Exception {
        mvc.perform(get(rota).with(ADMIN).param("ate", "+999999999-12-31"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.ate").exists());
        mvc.perform(get(rota).with(ADMIN).param("de", "-999999999-01-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.de").exists());
        mvc.perform(get(rota).with(ADMIN).param("de", "2026-02-01").param("ate", "2026-01-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.de").exists());
        mvc.perform(get(rota).with(ADMIN).param("de", "2026-01-01").param("ate", "2026-01-31"))
                .andExpect(status().isOk());
    }
}
