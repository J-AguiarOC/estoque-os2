package com.estoque.web;

import com.estoque.service.IntegrationTestBase;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** /api/clientes: cadastro, busca, duplicidade e a tabela de permissões por perfil. */
class ClienteIntegrationTest extends IntegrationTestBase {

    private static final String MARIA =
            "{\"nome\":\"Maria Souza\",\"documento\":\"529.982.247-25\",\"telefone\":\"(11) 98765-4321\","
                    + "\"email\":\"Maria@Exemplo.com\"}";

    @Autowired ObjectMapper json;

    private ResultActions criar(String corpo) throws Exception {
        return mvc.perform(post("/api/clientes").contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private long criarMaria() throws Exception {
        String corpo = criar(MARIA).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(corpo).get("id").asLong();
    }

    @Test
    @WithMockUser(roles = "CAIXA")
    void caixaCadastraClienteComDocumentoNormalizado() throws Exception {
        criar(MARIA)
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/clientes/")))
                .andExpect(jsonPath("$.nome").value("Maria Souza"))
                .andExpect(jsonPath("$.documento").value("52998224725"))
                .andExpect(jsonPath("$.email").value("maria@exemplo.com"))
                .andExpect(jsonPath("$.ativo").value(true));
    }

    @Test
    @WithMockUser(roles = "VENDAS")
    void soONomeEObrigatorio() throws Exception {
        criar("{\"nome\":\"Balcão\"}").andExpect(status().isCreated()).andExpect(jsonPath("$.documento").isEmpty());
        criar("{\"nome\":\"\"}").andExpect(status().isBadRequest()).andExpect(jsonPath("$.erros.nome").exists());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void documentoInvalidoEmailETelefoneDao400PorCampo() throws Exception {
        criar("{\"nome\":\"X\",\"documento\":\"529.982.247-24\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.documento").value(containsString("CPF inválido")));
        criar("{\"nome\":\"X\",\"email\":\"sem-arroba\",\"telefone\":\"abc\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.email").exists())
                .andExpect(jsonPath("$.erros.telefone").exists());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void documentoRepetidoDa409MesmoComOutraPontuacao() throws Exception {
        long id = criarMaria();
        criar("{\"nome\":\"Outra\",\"documento\":\"52998224725\"}").andExpect(status().isConflict());

        criar("{\"nome\":\"Outra\",\"documento\":\"11.222.333/0001-81\"}").andExpect(status().isCreated());
        mvc.perform(put("/api/clientes/{id}", id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Maria\",\"documento\":\"11222333000181\"}"))
                .andExpect(status().isConflict());
        // manter o próprio documento não é duplicidade
        mvc.perform(put("/api/clientes/{id}", id).contentType(MediaType.APPLICATION_JSON).content(MARIA))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "CAIXA")
    void buscaPorParteDoNomeOuComecoDoDocumento() throws Exception {
        criarMaria();
        criar("{\"nome\":\"João Lima\",\"documento\":\"11.222.333/0001-81\"}").andExpect(status().isCreated());

        mvc.perform(get("/api/clientes").param("q", "souz"))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].nome").value("Maria Souza"));
        mvc.perform(get("/api/clientes").param("q", "11.222"))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].nome").value("João Lima"));
        mvc.perform(get("/api/clientes"))
                .andExpect(jsonPath("$.content[0].nome").value("João Lima")) // ordem por nome
                .andExpect(jsonPath("$.page.totalElements").value(2));
        mvc.perform(get("/api/clientes").param("sort", "email")).andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void inativadoSaiDaBuscaEVoltaAoReativar() throws Exception {
        long id = criarMaria();
        mvc.perform(delete("/api/clientes/{id}", id)).andExpect(status().isNoContent());
        mvc.perform(get("/api/clientes")).andExpect(jsonPath("$.content.length()").value(0));
        mvc.perform(get("/api/clientes").param("inativos", "true"))
                .andExpect(jsonPath("$.content[0].ativo").value(false));
        mvc.perform(post("/api/clientes/{id}/reativar", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ativo").value(true));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void clienteInexistenteDa404() throws Exception {
        mvc.perform(get("/api/clientes/999999")).andExpect(status().isNotFound());
    }

    // ---------- permissões ----------

    @Test
    @WithMockUser(roles = "ESTOQUE")
    void estoqueNaoVeNemCadastraClientes() throws Exception {
        mvc.perform(get("/api/clientes")).andExpect(status().isForbidden());
        criar(MARIA).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "CAIXA")
    void caixaNaoAlteraNemInativa() throws Exception {
        long id = criarMaria();
        mvc.perform(put("/api/clientes/{id}", id).contentType(MediaType.APPLICATION_JSON).content(MARIA))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/clientes/{id}", id)).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "VENDAS")
    void vendasAlteraMasNaoInativaNemReativa() throws Exception {
        long id = criarMaria();
        mvc.perform(put("/api/clientes/{id}", id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Maria S. Lima\",\"documento\":\"529.982.247-25\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Maria S. Lima"))
                .andExpect(jsonPath("$.email").isEmpty()); // PUT substitui: e-mail omitido fica vazio
        mvc.perform(delete("/api/clientes/{id}", id)).andExpect(status().isForbidden());
        mvc.perform(post("/api/clientes/{id}/reativar", id)).andExpect(status().isForbidden());
    }

    @Test
    void semLoginDa401() throws Exception {
        mvc.perform(get("/api/clientes")).andExpect(status().isUnauthorized());
    }
}
