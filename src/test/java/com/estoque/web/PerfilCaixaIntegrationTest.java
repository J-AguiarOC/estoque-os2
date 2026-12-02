package com.estoque.web;

import com.estoque.service.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Perfil CAIXA e as permissões do PDV (tabela da seção 5 do escopo).
 * As rotas de venda (/api/vendas) chegam na etapa 4C, mas a barreira por perfil já vale.
 */
class PerfilCaixaIntegrationTest extends IntegrationTestBase {

    private static final String PRODUTO_JSON = "{\"sku\":\"X\",\"nome\":\"X\",\"precoCusto\":1,\"precoVenda\":2}";

    /** Prova também a migração V5 (o CHECK de perfil aceita CAIXA). */
    @Test
    void adminCriaOperadorDeCaixaQueEntraNoSistema() throws Exception {
        mvc.perform(post("/api/usuarios").with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"login\":\"caixa1\",\"nome\":\"Operador\",\"senha\":\"Balcao2026x\",\"perfil\":\"CAIXA\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.perfil").value("CAIXA"));

        mvc.perform(get("/api/caixas").with(httpBasic("caixa1", "Balcao2026x"))).andExpect(status().isOk());
        mvc.perform(get("/api/produtos").with(httpBasic("caixa1", "Balcao2026x"))).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "caixa1", roles = "CAIXA")
    void caixaConsultaProdutosSemVerOCusto() throws Exception {
        Long id = produto("P-1", "10.00", "25.00", 3);

        mvc.perform(get("/api/produtos/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.precoVenda").value(25.00))
                .andExpect(jsonPath("$.precoCusto").doesNotExist());
        mvc.perform(get("/api/produtos").param("q", "P-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].precoCusto").doesNotExist());
        mvc.perform(get("/api/produtos/{id}/movimentacoes", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].precoUnitario").doesNotExist())
                .andExpect(jsonPath("$.content[0].valorTotal").doesNotExist());
    }

    @Test
    @WithMockUser(username = "caixa1", roles = "CAIXA")
    void caixaNaoCadastraNemAlteraProdutoNemMovimentaEstoque() throws Exception {
        Long id = produto("P-1", "10.00", "25.00", 0);

        mvc.perform(post("/api/produtos").contentType(MediaType.APPLICATION_JSON).content(PRODUTO_JSON))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/produtos/{id}", id).contentType(MediaType.APPLICATION_JSON).content(PRODUTO_JSON))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/produtos/{id}/movimentacoes", id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"ENTRADA\",\"quantidade\":1}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "caixa1", roles = "CAIXA")
    void caixaNaoAcessaOrdensDeServicoUsuariosAuditoriaNemRelatorios() throws Exception {
        mvc.perform(get("/api/ordens-servico")).andExpect(status().isForbidden());
        mvc.perform(post("/api/ordens-servico").contentType(MediaType.APPLICATION_JSON)
                .content("{\"cliente\":\"Teste\"}")).andExpect(status().isForbidden());
        mvc.perform(patch("/api/ordens-servico/1/finalizar")).andExpect(status().isForbidden());
        mvc.perform(get("/api/usuarios")).andExpect(status().isForbidden());
        mvc.perform(get("/api/auditoria")).andExpect(status().isForbidden());
        mvc.perform(get("/api/relatorios/baixo-estoque")).andExpect(status().isForbidden());
        mvc.perform(get("/api/relatorios/estoque/valor")).andExpect(status().isForbidden());
        mvc.perform(get("/api/relatorios/curva-abc")).andExpect(status().isForbidden());
    }

    /**
     * Relatórios de vendas (etapa 6, escopo seção 5: "só o próprio caixa"): o CAIXA acessa, mas sempre
     * filtrado pelo próprio login, mesmo pedindo outro operador (detalhes em RelatorioVendasIntegrationTest).
     */
    @Test
    @WithMockUser(username = "caixa1", roles = "CAIXA")
    void caixaVeRelatoriosDeVendasSoDosPropriosDados() throws Exception {
        mvc.perform(get("/api/relatorios/vendas/periodo").param("operador", "outro"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.operador").value("caixa1"));
    }

    @Test
    @WithMockUser(username = "estoquista1", roles = "ESTOQUE")
    void estoqueNaoUsaOPdv() throws Exception {
        mvc.perform(get("/api/caixas")).andExpect(status().isForbidden());
        mvc.perform(post("/api/caixas/abrir").contentType(MediaType.APPLICATION_JSON)
                .content("{\"fundoTroco\":100}")).andExpect(status().isForbidden());
        mvc.perform(post("/api/vendas").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/vendas")).andExpect(status().isForbidden());
        mvc.perform(get("/api/relatorios/vendas/periodo")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "caixa1", roles = "CAIXA")
    void caixaNaoCancelaNemDevolveVenda() throws Exception {
        mvc.perform(post("/api/vendas/1/cancelar").contentType(MediaType.APPLICATION_JSON)
                .content("{\"motivo\":\"Teste\"}")).andExpect(status().isForbidden());
        mvc.perform(post("/api/vendas/1/devolucoes").contentType(MediaType.APPLICATION_JSON)
                .content("{}")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "vendedor1", roles = "VENDAS")
    void vendasNaoCancelaNemDevolveVenda() throws Exception {
        mvc.perform(post("/api/vendas/1/cancelar").contentType(MediaType.APPLICATION_JSON)
                .content("{\"motivo\":\"Teste\"}")).andExpect(status().isForbidden());
        mvc.perform(post("/api/vendas/1/devolucoes").contentType(MediaType.APPLICATION_JSON)
                .content("{}")).andExpect(status().isForbidden());
    }
}
