package com.estoque.web;

import com.estoque.service.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SecurityIntegrationTest extends IntegrationTestBase {

    @Test
    void semLoginRetorna401() throws Exception {
        mvc.perform(get("/api/produtos")).andExpect(status().isUnauthorized());
    }

    @Test
    void senhaErradaRetorna401() throws Exception {
        mvc.perform(get("/api/produtos").with(httpBasic("admin", "senha-errada")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminCriadoPeloBootstrapEntraComASenhaConfigurada() throws Exception {
        mvc.perform(get("/api/produtos").with(httpBasic("admin", "admin123")))
                .andExpect(status().isOk());
    }

    @Test
    void healthEhPublico() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "VENDAS")
    void vendasNaoCadastraProduto() throws Exception {
        mvc.perform(post("/api/produtos").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"X\",\"nome\":\"X\",\"precoCusto\":1,\"precoVenda\":2}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "VENDAS")
    void vendasConsultaProdutosMasNaoVeValorDeEstoque() throws Exception {
        mvc.perform(get("/api/produtos")).andExpect(status().isOk());
        mvc.perform(get("/api/relatorios/estoque/valor")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "VENDAS")
    void vendasAbreOrdemDeServico() throws Exception {
        mvc.perform(post("/api/ordens-servico").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cliente\":\"Teste\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    @WithMockUser(roles = "ESTOQUE")
    void estoqueNaoGerenciaUsuarios() throws Exception {
        mvc.perform(get("/api/usuarios")).andExpect(status().isForbidden());
    }
}
