package com.estoque.web;

import com.estoque.model.Perfil;
import com.estoque.model.Usuario;
import com.estoque.repository.UsuarioRepository;
import com.estoque.service.IntegrationTestBase;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Quem cancelou ou mudou preço fica registrado, com o login real de quem fez (httpBasic, sem mock). */
class AuditoriaIntegrationTest extends IntegrationTestBase {

    private static final String SENHA = "Balcao2026x";
    private static final RequestPostProcessor ADMIN = httpBasic("admin", "admin123");
    private static final RequestPostProcessor VENDEDOR = httpBasic("vendedor1", SENHA);
    private static final RequestPostProcessor ESTOQUISTA = httpBasic("estoquista1", SENHA);

    @Autowired UsuarioRepository usuarios;
    @Autowired PasswordEncoder encoder;
    @Autowired ObjectMapper json;

    @BeforeEach
    void usuarios() {
        usuarios.save(new Usuario("vendedor1", "Vendedor", encoder.encode(SENHA), Perfil.VENDAS));
        usuarios.save(new Usuario("estoquista1", "Estoquista", encoder.encode(SENHA), Perfil.ESTOQUE));
    }

    private long abrirOs(String itensJson) throws Exception {
        return abrirOs(VENDEDOR, itensJson);
    }

    private long abrirOs(RequestPostProcessor quem, String itensJson) throws Exception {
        String corpo = mvc.perform(post("/api/ordens-servico").with(quem).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cliente\":\"Cliente\",\"itens\":" + itensJson + "}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(corpo).get("id").asLong();
    }

    private JsonNode auditoria(String entidade, long id) throws Exception {
        String corpo = mvc.perform(get("/api/auditoria").with(ADMIN)
                        .param("entidade", entidade).param("entidadeId", String.valueOf(id)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(corpo).get("content");
    }

    @Test
    void cancelamentoDeOsRegistraQuemCancelou() throws Exception {
        long os = abrirOs("[]");

        mvc.perform(patch("/api/ordens-servico/{id}/cancelar", os).with(VENDEDOR)).andExpect(status().isOk());

        JsonNode registros = auditoria("ORDEM_SERVICO", os);
        assertThat(registros).hasSize(1);
        assertThat(registros.get(0).get("usuario").asText()).isEqualTo("vendedor1");
        assertThat(registros.get(0).get("acao").asText()).isEqualTo("CANCELAMENTO_OS");
        assertThat(registros.get(0).get("valorAnterior").asText()).isEqualTo("ABERTA");
        assertThat(registros.get(0).get("valorNovo").asText()).isEqualTo("CANCELADA");
    }

    /** O registro é gravado na transação da ação: se a ação é recusada, não fica rastro. */
    @Test
    void cancelamentoRecusadoNaoGeraRegistro() throws Exception {
        long os = abrirOs("[]");
        mvc.perform(patch("/api/ordens-servico/{id}/iniciar", os).with(VENDEDOR)).andExpect(status().isOk());
        mvc.perform(patch("/api/ordens-servico/{id}/finalizar", os).with(VENDEDOR)).andExpect(status().isOk());

        mvc.perform(patch("/api/ordens-servico/{id}/cancelar", os).with(VENDEDOR))
                .andExpect(status().isUnprocessableEntity());

        assertThat(auditoria("ORDEM_SERVICO", os)).isEmpty();
    }

    @Test
    void alteracaoDePrecoDoProdutoRegistraValorAntigoENovo() throws Exception {
        long id = produto("P-1", "10.00", "25.00", 0);
        String corpo = "{\"sku\":\"P-1\",\"nome\":\"Produto\",\"precoCusto\":10,\"precoVenda\":%s}";

        mvc.perform(put("/api/produtos/{id}", id).with(ESTOQUISTA).contentType(MediaType.APPLICATION_JSON)
                        .content(corpo.formatted("29.90")))
                .andExpect(status().isOk());

        JsonNode registros = auditoria("PRODUTO", id);
        assertThat(registros).hasSize(1);
        assertThat(registros.get(0).get("usuario").asText()).isEqualTo("estoquista1");
        assertThat(registros.get(0).get("acao").asText()).isEqualTo("ALTERACAO_PRECO_PRODUTO");
        assertThat(registros.get(0).get("campo").asText()).isEqualTo("precoVenda");
        assertThat(registros.get(0).get("valorAnterior").asText()).isEqualTo("25.00");
        assertThat(registros.get(0).get("valorNovo").asText()).isEqualTo("29.90");
    }

    @Test
    void putSemMudarPrecoNaoGeraRegistro() throws Exception {
        long id = produto("P-1", "10.00", "25.00", 0);

        mvc.perform(put("/api/produtos/{id}", id).with(ESTOQUISTA).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"P-1\",\"nome\":\"Outro nome\",\"precoCusto\":10.0,\"precoVenda\":25}"))
                .andExpect(status().isOk());

        assertThat(auditoria("PRODUTO", id)).isEmpty();
    }

    @Test
    void precoManualNoItemDaOsRegistraUmaVezSo() throws Exception {
        long produto = produto("P-1", "10.00", "25.00", 0);
        String itens = "[{\"produtoId\":%d,\"quantidade\":1,\"precoUnitario\":0}]".formatted(produto);

        long os = abrirOs(ADMIN, itens); // preço manual é só do ADMIN (AUDITORIA #13)
        JsonNode registros = auditoria("ORDEM_SERVICO", os);
        assertThat(registros).hasSize(1);
        assertThat(registros.get(0).get("usuario").asText()).isEqualTo("admin");
        assertThat(registros.get(0).get("acao").asText()).isEqualTo("PRECO_MANUAL_ITEM_OS");
        assertThat(registros.get(0).get("valorAnterior").asText()).isEqualTo("25.00");
        assertThat(registros.get(0).get("valorNovo").asText()).isEqualTo("0.00");

        // o vendedor reenvia a mesma OS (ex.: corrigir o cliente) com o preço já gravado: passa e não gera registro
        mvc.perform(put("/api/ordens-servico/{id}", os).with(VENDEDOR).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cliente\":\"Cliente corrigido\",\"itens\":" + itens + "}"))
                .andExpect(status().isOk());
        assertThat(auditoria("ORDEM_SERVICO", os)).hasSize(1);
    }

    @Test
    void itemPeloPrecoDeVendaNaoGeraRegistro() throws Exception {
        long produto = produto("P-1", "10.00", "25.00", 0);

        long os = abrirOs("[{\"produtoId\":%d,\"quantidade\":2}]".formatted(produto));

        assertThat(auditoria("ORDEM_SERVICO", os)).isEmpty();
    }

    @Test
    void somenteAdminConsultaAAuditoria() throws Exception {
        mvc.perform(get("/api/auditoria").with(VENDEDOR)).andExpect(status().isForbidden());
        mvc.perform(get("/api/auditoria").with(ESTOQUISTA)).andExpect(status().isForbidden());
        mvc.perform(get("/api/auditoria").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());
    }
    private JsonNode consultar(String... params) throws Exception {
        var req = get("/api/auditoria").with(ADMIN);
        for (int i = 0; i < params.length; i += 2) {
            req = req.param(params[i], params[i + 1]);
        }
        String corpo = mvc.perform(req).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(corpo).get("content");
    }

    @Test
    void filtraPorAcaoUsuarioPeriodoEEntidade() throws Exception {
        long os = abrirOs("[]");
        mvc.perform(patch("/api/ordens-servico/{id}/cancelar", os).with(VENDEDOR)).andExpect(status().isOk());
        long produto = produto("P-1", "10.00", "25.00", 0);
        mvc.perform(put("/api/produtos/{id}", produto).with(ESTOQUISTA).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"P-1\",\"nome\":\"Produto\",\"precoCusto\":10,\"precoVenda\":30}"))
                .andExpect(status().isOk());
        String hoje = java.time.LocalDate.now().toString();
        String amanha = java.time.LocalDate.now().plusDays(1).toString();

        assertThat(consultar()).hasSize(2);
        assertThat(consultar("acao", "CANCELAMENTO_OS")).singleElement()
                .satisfies(r -> assertThat(r.get("entidadeId").asLong()).isEqualTo(os));
        assertThat(consultar("usuario", "ESTOQUISTA1")).singleElement() // login sem diferença de maiúsculas
                .satisfies(r -> assertThat(r.get("acao").asText()).isEqualTo("ALTERACAO_PRECO_PRODUTO"));
        assertThat(consultar("entidade", "produto")).hasSize(1);
        assertThat(consultar("de", hoje, "ate", hoje)).hasSize(2);
        assertThat(consultar("de", amanha)).isEmpty();
        assertThat(consultar("acao", "CANCELAMENTO_OS", "usuario", "estoquista1")).isEmpty();
    }

    @Test
    void periodoInvertidoOuAcaoDesconhecidaDa400() throws Exception {
        mvc.perform(get("/api/auditoria").with(ADMIN).param("de", "2026-12-10").param("ate", "2026-12-01"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/auditoria").with(ADMIN).param("acao", "NAO_EXISTE"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void soOAdminConsultaAAuditoria() throws Exception {
        mvc.perform(get("/api/auditoria").with(VENDEDOR)).andExpect(status().isForbidden());
        mvc.perform(get("/api/auditoria").with(ESTOQUISTA)).andExpect(status().isForbidden());
    }
}
