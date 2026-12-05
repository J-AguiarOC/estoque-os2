package com.estoque.web;

import com.estoque.service.IntegrationTestBase;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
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
    void caixaCadastraClienteEVeODocumentoMascarado() throws Exception {
        criar(MARIA)
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/clientes/")))
                .andExpect(jsonPath("$.nome").value("Maria Souza"))
                .andExpect(jsonPath("$.documento").value("***982247**")) // LGPD (#41): só o ADMIN vê inteiro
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

    /** #57: o documento de um cliente inativo continua ocupado; a mensagem diz isso, em vez de só "duplicado". */
    @Test
    @WithMockUser(roles = "ADMIN")
    void recadastrarDocumentoDeClienteInativoAvisaQueEleEstaInativo() throws Exception {
        long id = criarMaria();
        mvc.perform(delete("/api/clientes/{id}", id)).andExpect(status().isNoContent());
        criar("{\"nome\":\"Maria S.\",\"documento\":\"52998224725\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("inativo")))
                .andExpect(jsonPath("$.detail").value(containsString("reativ")));
        criar("{\"nome\":\"Outra\",\"documento\":\"11.222.333/0001-81\"}").andExpect(status().isCreated());
        mvc.perform(put("/api/clientes/{id}", id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Maria\",\"documento\":\"11222333000181\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.not(containsString("inativo"))));
    }

    /** #57: alteração, inativação e reativação de cliente ficam na auditoria; o documento, mascarado. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    void alteracaoEInativacaoDeClienteVaoParaAAuditoria() throws Exception {
        long id = criarMaria();
        mvc.perform(put("/api/clientes/{id}", id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Maria Lima\",\"documento\":\"11.222.333/0001-81\","
                                + "\"telefone\":\"(11) 98765-4321\",\"email\":\"maria@exemplo.com\"}"))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/clientes/{id}", id)).andExpect(status().isNoContent());
        mvc.perform(post("/api/clientes/{id}/reativar", id)).andExpect(status().isOk());

        // mais recente primeiro; telefone e e-mail não mudaram, então não aparecem
        String corpo = mvc.perform(get("/api/auditoria").param("entidade", "CLIENTE")
                        .param("entidadeId", String.valueOf(id)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(4))
                .andExpect(jsonPath("$.content[0].acao").value("STATUS_CLIENTE"))
                .andExpect(jsonPath("$.content[0].valorNovo").value("true"))
                .andExpect(jsonPath("$.content[0].usuario").value("admin"))
                .andExpect(jsonPath("$.content[1].acao").value("STATUS_CLIENTE"))
                .andExpect(jsonPath("$.content[1].valorNovo").value("false"))
                .andExpect(jsonPath("$.content[2].acao").value("ALTERACAO_CLIENTE"))
                .andExpect(jsonPath("$.content[2].campo").value("documento"))
                .andExpect(jsonPath("$.content[2].valorAnterior").value("***982247**"))
                .andExpect(jsonPath("$.content[2].valorNovo").value("**222333******"))
                .andExpect(jsonPath("$.content[3].campo").value("nome"))
                .andExpect(jsonPath("$.content[3].valorAnterior").value("Maria Souza"))
                .andExpect(jsonPath("$.content[3].valorNovo").value("Maria Lima"))
                .andReturn().getResponse().getContentAsString();
        // o documento inteiro não se espalha para a auditoria
        org.assertj.core.api.Assertions.assertThat(corpo).doesNotContain("52998224725").doesNotContain("11222333000181");
    }

    /** % e _ no começo do documento são texto, não curinga (regra das buscas com LIKE). */
    @Test
    @WithMockUser(roles = "ADMIN")
    void buscaPorComecoDoDocumentoNaoAceitaCuringa() throws Exception {
        criarMaria();
        mvc.perform(get("/api/clientes").param("q", "529"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(1));
        mvc.perform(get("/api/clientes").param("q", "%"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(0));
        mvc.perform(get("/api/clientes").param("q", "5_9"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(0));
    }

    /** Nome e e-mail aceitam 120 caracteres; a auditoria guarda os dois valores inteiros (V16). */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    void alterarClienteComNomeEEmailDe120CaracteresVaiInteiroParaAAuditoria() throws Exception {
        long id = criarMaria();
        String nomeLongo = "N".repeat(120);
        String emailLongo = "e".repeat(60) + "@" + "d".repeat(45) + ".com"; // 110: a parte local vai até 64
        mvc.perform(put("/api/clientes/{id}", id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"" + nomeLongo + "\",\"email\":\"" + emailLongo + "\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/auditoria").param("entidade", "CLIENTE").param("entidadeId", String.valueOf(id)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.campo == 'nome')].valorNovo").value(nomeLongo))
                .andExpect(jsonPath("$.content[?(@.campo == 'email')].valorNovo").value(emailLongo));
    }

    /** #57/#19: cadastros simultâneos do mesmo documento: um passa, os outros recebem a mensagem do documento. */
    @Test
    void cadastrosSimultaneosDoMesmoDocumentoTemMensagemClara() throws Exception {
        int tentativas = 6;
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(tentativas);
        java.util.concurrent.CountDownLatch largada = new java.util.concurrent.CountDownLatch(1);
        java.util.List<java.util.concurrent.Future<org.springframework.mock.web.MockHttpServletResponse>> respostas =
                new java.util.ArrayList<>();
        for (int i = 0; i < tentativas; i++) {
            respostas.add(pool.submit(() -> {
                largada.await();
                return mvc.perform(post("/api/clientes").with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(MARIA)).andReturn().getResponse();
            }));
        }
        largada.countDown();
        int criados = 0;
        for (var f : respostas) {
            var r = f.get(30, java.util.concurrent.TimeUnit.SECONDS);
            if (r.getStatus() == 201) {
                criados++;
            } else {
                org.assertj.core.api.Assertions.assertThat(r.getStatus()).isEqualTo(409);
                org.assertj.core.api.Assertions.assertThat(r.getContentAsString(java.nio.charset.StandardCharsets.UTF_8))
                        .contains("Já existe um cliente com este CPF/CNPJ");
            }
        }
        pool.shutdown();
        org.assertj.core.api.Assertions.assertThat(criados).isEqualTo(1);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminBuscaPorParteDoNomeOuComecoDoDocumentoEVeTudo() throws Exception {
        criarMaria();
        criar("{\"nome\":\"João Lima\",\"documento\":\"11.222.333/0001-81\"}").andExpect(status().isCreated());

        mvc.perform(get("/api/clientes").param("q", "souz"))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].nome").value("Maria Souza"))
                .andExpect(jsonPath("$.content[0].documento").value("52998224725"));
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
    void buscaDeClienteTrataCuringasComoTexto() throws Exception {
        criar("{\"nome\":\"Ana Silva\"}").andExpect(status().isCreated());
        criar("{\"nome\":\"Ana_Silva\"}").andExpect(status().isCreated());
        mvc.perform(get("/api/clientes").param("q", "a_s"))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].nome").value("Ana_Silva"));
    }

    // ---------- LGPD no balcão (#41) ----------

    @Test
    @WithMockUser(roles = "ADMIN")
    void balcaoNaoListaABaseInteiraNemEnumeraPorComecoDeDocumento() throws Exception {
        criarMaria();
        criar("{\"nome\":\"João Lima\",\"documento\":\"11.222.333/0001-81\"}").andExpect(status().isCreated());

        for (String perfil : new String[] {"CAIXA", "VENDAS"}) {
            var balcao = user("balcao").roles(perfil);
            mvc.perform(get("/api/clientes").with(balcao))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.erros.q").exists());
            mvc.perform(get("/api/clientes").param("q", "ma").with(balcao)).andExpect(status().isBadRequest());
            mvc.perform(get("/api/clientes").param("q", "souz").with(balcao))
                    .andExpect(jsonPath("$.content[0].documento").value("***982247**"))
                    .andExpect(jsonPath("$.content[0].telefone").value("(11) 98765-4321"));
            // começo do documento não acha; o documento inteiro acha
            mvc.perform(get("/api/clientes").param("q", "11.222").with(balcao))
                    .andExpect(jsonPath("$.content.length()").value(0));
            mvc.perform(get("/api/clientes").param("q", "11.222.333/0001-81").with(balcao))
                    .andExpect(jsonPath("$.content.length()").value(1))
                    .andExpect(jsonPath("$.content[0].documento").value("**222333******"));
            mvc.perform(get("/api/clientes").param("q", "lima").param("size", "500").with(balcao))
                    .andExpect(jsonPath("$.page.size").value(50));
        }
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void vendasAlteraOClienteMasNaoTrocaNemApagaODocumento() throws Exception {
        long id = criarMaria();
        var vendas = user("vendas").roles("VENDAS");
        // o formulário devolve a máscara (ou nada): o documento fica como estava
        for (String doc : new String[] {"\"***982247**\"", "\"\"", "null"}) {
            mvc.perform(put("/api/clientes/{id}", id).with(vendas).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"nome\":\"Maria S.\",\"documento\":" + doc + "}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.documento").value("***982247**"));
        }
        mvc.perform(put("/api/clientes/{id}", id).with(vendas).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Maria S.\",\"documento\":\"11.222.333/0001-81\"}"))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(get("/api/clientes/{id}", id)).andExpect(jsonPath("$.documento").value("52998224725"));

        // cliente sem documento: o balcão pode informar o primeiro
        long semDoc = json.readTree(criar("{\"nome\":\"Sem Doc\"}").andReturn().getResponse().getContentAsString())
                .get("id").asLong();
        mvc.perform(put("/api/clientes/{id}", semDoc).with(vendas).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Sem Doc\",\"documento\":\"11.222.333/0001-81\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documento").value("**222333******"));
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
