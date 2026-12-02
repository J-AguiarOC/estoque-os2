package com.estoque.web;

import com.estoque.service.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Paginação e ordenação nas listagens. O Swagger preenchia o exemplo
 * {@code page=0&size=1&sort=string}, e um sort inexistente virava ORDER BY e dava 500.
 * Listas de ordem fixa ignoram o sort; as que ordenam aceitam só alguns campos (senão 400).
 */
@WithMockUser(username = "admin", roles = "ADMIN")
class PaginacaoIntegrationTest extends IntegrationTestBase {

    private static final String PRODUTO = "{\"sku\":\"%s\",\"nome\":\"%s\",\"precoCusto\":%s,\"precoVenda\":%s}";

    // ---------- ordem fixa: o sort enviado é ignorado ----------

    @Test
    void auditoriaIgnoraOSortEMantemOsMaisRecentesPrimeiro() throws Exception {
        Long id = produto("A-1", "1.00", "2.00", 0);
        mvc.perform(put("/api/produtos/{id}", id).contentType(MediaType.APPLICATION_JSON)
                .content(PRODUTO.formatted("A-1", "Produto A-1", "1.00", "3.00"))).andExpect(status().isOk());
        mvc.perform(put("/api/produtos/{id}", id).contentType(MediaType.APPLICATION_JSON)
                .content(PRODUTO.formatted("A-1", "Produto A-1", "1.00", "4.00"))).andExpect(status().isOk());

        mvc.perform(get("/api/auditoria").param("page", "0").param("size", "1").param("sort", "string"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].valorNovo").value("4.00"))
                .andExpect(jsonPath("$.page.totalElements").value(2));
    }

    @Test
    void caixasIgnoramOSort() throws Exception {
        mvc.perform(post("/api/caixas/abrir").contentType(MediaType.APPLICATION_JSON).content("{\"fundoTroco\":50}"))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/caixas").param("status", "ABERTO").param("page", "0").param("size", "1")
                        .param("sort", "string"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].operador").value("admin"));
    }

    @Test
    void movimentacoesIgnoramOSort() throws Exception {
        Long id = produto("A-1", "1.00", "2.00", 5);

        mvc.perform(get("/api/produtos/{id}/movimentacoes", id).param("sort", "string"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1));
    }

    // ---------- listas que ordenam: só campos conhecidos ----------

    @Test
    void produtosOrdenamPorCampoPermitido() throws Exception {
        produto("A-1", "1.00", "2.00", 0);
        produto("B-1", "1.00", "2.00", 0);

        mvc.perform(get("/api/produtos").param("sort", "nome,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].sku").value("B-1"))
                .andExpect(jsonPath("$.content[1].sku").value("A-1"));
    }

    @Test
    void produtosRecusamCampoDesconhecidoCom400() throws Exception {
        mvc.perform(get("/api/produtos").param("page", "0").param("size", "1").param("sort", "string"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.sort").value(org.hamcrest.Matchers.containsString("nome")));
    }

    /** Ordenar pelo custo revelaria a ordem dos custos a quem não pode vê-los (VENDAS, CAIXA). */
    @Test
    void produtosNaoOrdenamPeloCusto() throws Exception {
        mvc.perform(get("/api/produtos").param("sort", "precoCusto,desc").with(user("v").roles("VENDAS")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.sort").exists());
    }

    @Test
    void ordensDeServicoOrdenamPorCampoPermitidoERecusamOResto() throws Exception {
        mvc.perform(get("/api/ordens-servico").param("sort", "dataAbertura,asc")).andExpect(status().isOk());
        mvc.perform(get("/api/ordens-servico").param("sort", "cliente")).andExpect(status().isOk());

        mvc.perform(get("/api/ordens-servico").param("sort", "string"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.sort").exists());
    }

    // ---------- documentação (Swagger) ----------

    @Test
    void swaggerMostraPageSizeESortNoLugarDoPageableObrigatorio() throws Exception {
        String[] rotas = {"/api/auditoria", "/api/caixas", "/api/produtos", "/api/produtos/{id}/movimentacoes",
                "/api/ordens-servico"};
        for (String rota : rotas) {
            String nomes = "$.paths['%s'].get.parameters[*].name".formatted(rota);
            String obrigatorios = "$.paths['%s'].get.parameters[?(@.required == true)].name".formatted(rota);
            mvc.perform(get("/v3/api-docs"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath(nomes, hasItems("page", "size", "sort")))
                    .andExpect(jsonPath(nomes, not(hasItem("pageable"))))
                    .andExpect(jsonPath(obrigatorios, not(hasItem("page"))))
                    .andExpect(jsonPath(obrigatorios, not(hasItem("size"))))
                    .andExpect(jsonPath(obrigatorios, not(hasItem("sort"))));
        }
    }
}
