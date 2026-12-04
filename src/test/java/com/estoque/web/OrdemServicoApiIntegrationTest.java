package com.estoque.web;

import com.estoque.model.Perfil;
import com.estoque.model.Usuario;
import com.estoque.repository.UsuarioRepository;
import com.estoque.service.IntegrationTestBase;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** OS pela API, com usuários reais: validação, filtros, cliente do cadastro e a via impressa. */
class OrdemServicoApiIntegrationTest extends IntegrationTestBase {

    private static final String SENHA = "Balcao2026x";
    private static final RequestPostProcessor VENDEDOR = httpBasic("vendedor1", SENHA);
    private static final RequestPostProcessor ESTOQUISTA = httpBasic("estoquista1", SENHA);
    private static final RequestPostProcessor CAIXA = httpBasic("caixa1", SENHA);

    @Autowired UsuarioRepository usuarios;
    @Autowired PasswordEncoder encoder;
    @Autowired ObjectMapper json;

    @BeforeEach
    void usuarios() {
        usuarios.save(new Usuario("vendedor1", "Vendedor", encoder.encode(SENHA), Perfil.VENDAS));
        usuarios.save(new Usuario("estoquista1", "Estoquista", encoder.encode(SENHA), Perfil.ESTOQUE));
        usuarios.save(new Usuario("caixa1", "Caixa", encoder.encode(SENHA), Perfil.CAIXA));
    }

    private long criar(String corpo) throws Exception {
        String resposta = mvc.perform(post("/api/ordens-servico").with(VENDEDOR)
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(resposta).get("id").asLong();
    }

    @Test
    void itemNuloNaListaDa400EmVezDe500() throws Exception {
        mvc.perform(post("/api/ordens-servico").with(VENDEDOR).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cliente\":\"Maria\",\"itens\":[null]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void quantidadeAbsurdaDa400() throws Exception {
        long p = produto("P-1", "1", "2", 0);
        mvc.perform(post("/api/ordens-servico").with(VENDEDOR).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cliente\":\"Maria\",\"itens\":[{\"produtoId\":%d,\"quantidade\":99999999}]}".formatted(p)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void semClienteNemCadastroDa400NoCampoCliente() throws Exception {
        mvc.perform(post("/api/ordens-servico").with(VENDEDOR).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"descricaoProblema\":\"x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.cliente").exists());
    }

    @Test
    void clienteDoCadastroVoltaComOIdNaListaENoDetalhe() throws Exception {
        String cliente = mvc.perform(post("/api/clientes").with(VENDEDOR).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Ana Paula\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long clienteId = json.readTree(cliente).get("id").asLong();

        long os = criar("{\"clienteId\":%d}".formatted(clienteId));

        mvc.perform(get("/api/ordens-servico/{id}", os).with(VENDEDOR))
                .andExpect(jsonPath("$.cliente").value("Ana Paula"))
                .andExpect(jsonPath("$.clienteId").value(clienteId));
        mvc.perform(get("/api/ordens-servico").with(ESTOQUISTA).param("clienteId", String.valueOf(clienteId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].clienteId").value(clienteId));
    }

    @Test
    void listaComPeriodoInvertidoDa400() throws Exception {
        mvc.perform(get("/api/ordens-servico").with(VENDEDOR).param("de", "2026-12-10").param("ate", "2026-12-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.de").exists());
    }

    @Test
    void comprovanteDaOsEscapaHtmlETemCspPropria() throws Exception {
        long p = produto("P-1", "1", "25", 5);
        long os = criar("{\"cliente\":\"<b>Maria</b>\",\"descricaoProblema\":\"Não liga\",\"valorMaoDeObra\":40,"
                + "\"itens\":[{\"produtoId\":%d,\"quantidade\":2}]}".formatted(p));

        mvc.perform(get("/api/ordens-servico/{id}/comprovante", os).with(ESTOQUISTA))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andExpect(header().string("Content-Security-Policy", Respostas.CSP_CUPOM))
                .andExpect(content().string(containsString("ORDEM DE SERVIÇO")))
                .andExpect(content().string(containsString("&lt;b&gt;Maria&lt;/b&gt;")))
                .andExpect(content().string(not(containsString("<b>Maria"))))
                .andExpect(content().string(containsString("SEM VALOR FISCAL")))
                .andExpect(content().string(containsString("90,00"))); // 40 + 2x25
    }

    @Test
    void caixaNaoAcessaOs() throws Exception {
        long os = criar("{\"cliente\":\"Maria\"}");
        mvc.perform(get("/api/ordens-servico/{id}/comprovante", os).with(CAIXA)).andExpect(status().isForbidden());
        mvc.perform(get("/api/ordens-servico").with(CAIXA)).andExpect(status().isForbidden());
    }
}
