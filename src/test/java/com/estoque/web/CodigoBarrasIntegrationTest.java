package com.estoque.web;

import com.estoque.service.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Código de barras no produto (V8) e a busca pelo leitor (escopo 4.1). */
@WithMockUser(roles = "ESTOQUE")
class CodigoBarrasIntegrationTest extends IntegrationTestBase {

    private static String json(String sku, String codigo) {
        String campo = codigo == null ? "" : ",\"codigoBarras\":\"%s\"".formatted(codigo);
        return "{\"sku\":\"%s\",\"nome\":\"Parafuso %s\",\"precoCusto\":1,\"precoVenda\":2%s}".formatted(sku, sku, campo);
    }

    private Long criar(String sku, String codigo) throws Exception {
        String corpo = mvc.perform(post("/api/produtos").contentType(MediaType.APPLICATION_JSON).content(json(sku, codigo)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return Long.valueOf(corpo.replaceAll(".*\"id\":(\\d+).*", "$1"));
    }

    @Test
    void criaComCodigoEOLeitorEncontraOProdutoComZerosAEsquerda() throws Exception {
        criar("PAR-1", "07891234567895");

        mvc.perform(get("/api/produtos/codigo/{c}", "07891234567895"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sku").value("PAR-1"))
                .andExpect(jsonPath("$.codigoBarras").value("07891234567895"));
        mvc.perform(get("/api/produtos/codigo/{c}", "7891234567895")).andExpect(status().isNotFound());
    }

    @Test
    void todosOsPerfisDoBalcaoConsultamPeloCodigo() throws Exception {
        criar("PAR-1", "78912345");
        for (String perfil : new String[] {"CAIXA", "VENDAS", "ADMIN"}) {
            mvc.perform(get("/api/produtos/codigo/{c}", "78912345").with(user("u").roles(perfil)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.sku").value("PAR-1"));
        }
    }

    @Test
    void codigoRepetidoDa409AoCriarEAoAtualizar() throws Exception {
        criar("PAR-1", "7891234567895");
        Long outro = criar("PAR-2", null);

        mvc.perform(post("/api/produtos").contentType(MediaType.APPLICATION_JSON).content(json("PAR-3", "7891234567895")))
                .andExpect(status().isConflict());
        mvc.perform(put("/api/produtos/{id}", outro).contentType(MediaType.APPLICATION_JSON)
                        .content(json("PAR-2", "7891234567895")))
                .andExpect(status().isConflict());
    }

    @Test
    void formatoInvalidoDa400() throws Exception {
        for (String codigo : new String[] {"1234567", "123456789012345", "78912345A", "7891 2345"}) {
            mvc.perform(post("/api/produtos").contentType(MediaType.APPLICATION_JSON).content(json("PAR-X", codigo)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.erros.codigoBarras").exists());
        }
    }

    @Test
    void atualizarSemOCampoMantemOCodigoEVazioRemove() throws Exception {
        Long id = criar("PAR-1", "7891234567895");

        mvc.perform(put("/api/produtos/{id}", id).contentType(MediaType.APPLICATION_JSON).content(json("PAR-1", null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigoBarras").value("7891234567895"));
        mvc.perform(put("/api/produtos/{id}", id).contentType(MediaType.APPLICATION_JSON).content(json("PAR-1", "")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigoBarras").doesNotExist());
        mvc.perform(get("/api/produtos/codigo/{c}", "7891234567895")).andExpect(status().isNotFound());

        // o código liberado pode ir para outro produto
        criar("PAR-2", "7891234567895");
    }

    @Test
    void buscaGeralAceitaOCodigoExato() throws Exception {
        criar("PAR-1", "7891234567895");
        criar("PAR-2", "7891234567000");

        mvc.perform(get("/api/produtos").param("q", "7891234567895"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].sku").value("PAR-1"));
        // parte do código não casa (só o código inteiro, como o leitor manda)
        mvc.perform(get("/api/produtos").param("q", "78912345"))
                .andExpect(jsonPath("$.content.length()").value(0));
    }

    @Test
    void produtoInativoNaoEhEncontradoPeloLeitor() throws Exception {
        Long id = criar("PAR-1", "7891234567895");
        mvc.perform(delete("/api/produtos/{id}", id)).andExpect(status().isNoContent());

        mvc.perform(get("/api/produtos/codigo/{c}", "7891234567895")).andExpect(status().isNotFound());
    }
}
