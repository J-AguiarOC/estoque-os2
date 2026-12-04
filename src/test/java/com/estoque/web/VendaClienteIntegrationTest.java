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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Cliente (opcional) do cadastro na venda, escopo 4.2: nome como retrato, comprovante e histórico. */
class VendaClienteIntegrationTest extends IntegrationTestBase {

    private static final String SENHA = "Balcao2026x";
    private static final RequestPostProcessor ADMIN = httpBasic("admin", "admin123");
    private static final RequestPostProcessor OP1 = httpBasic("op1", SENHA);

    @Autowired UsuarioRepository usuarios;
    @Autowired PasswordEncoder encoder;
    @Autowired ObjectMapper json;

    private long produto;

    @BeforeEach
    void preparar() throws Exception {
        usuarios.save(new Usuario("op1", "Operador 1", encoder.encode(SENHA), Perfil.CAIXA));
        produto = produto("PAR-1", "10.00", "25.00", 10);
        mvc.perform(post("/api/caixas/abrir").with(OP1).contentType(MediaType.APPLICATION_JSON)
                .content("{\"fundoTroco\":100}")).andExpect(status().isCreated());
    }

    private long cliente(String nome) throws Exception {
        String corpo = mvc.perform(post("/api/clientes").with(ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"" + nome + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(corpo).get("id").asLong();
    }

    private ResultActions vender(String chave, Long clienteId) throws Exception {
        String cliente = clienteId == null ? "" : ",\"clienteId\":" + clienteId;
        return mvc.perform(post("/api/vendas").with(OP1).header("Idempotency-Key", chave)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"itens\":[{\"produtoId\":%d,\"quantidade\":1}],\"pagamentos\":[{\"forma\":\"PIX\",\"valor\":25}]%s}"
                        .formatted(produto, cliente)));
    }

    private long id(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString()).get("id").asLong();
    }

    @Test
    void vendaComClienteGuardaONomeDaqueleMomentoEOMostraNoComprovante() throws Exception {
        long maria = cliente("Maria Souza");
        long venda = id(vender("venda-cli-1", maria)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.clienteId").value(maria))
                .andExpect(jsonPath("$.clienteNome").value("Maria Souza")));

        // renomear o cliente depois não reescreve a venda (retrato, como na OS)
        mvc.perform(put("/api/clientes/{id}", maria)
                        .with(ADMIN).contentType(MediaType.APPLICATION_JSON).content("{\"nome\":\"Maria Lima\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/vendas/{id}", venda).with(OP1)).andExpect(jsonPath("$.clienteNome").value("Maria Souza"));
        mvc.perform(get("/api/vendas/{id}/comprovante", venda).with(OP1))
                .andExpect(content().string(containsString("Cliente: Maria Souza")));
    }

    @Test
    void semClienteContinuaComoAntes() throws Exception {
        long venda = id(vender("venda-cli-2", null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.clienteId").isEmpty())
                .andExpect(jsonPath("$.clienteNome").isEmpty()));
        mvc.perform(get("/api/vendas/{id}/comprovante", venda).with(OP1))
                .andExpect(content().string(not(containsString("Cliente:"))));
    }

    @Test
    void clienteInativoDa422EInexistenteDa404SemGravarNada() throws Exception {
        long inativo = cliente("Inativo");
        mvc.perform(delete("/api/clientes/{id}", inativo).with(ADMIN)).andExpect(status().isNoContent());
        vender("venda-cli-3", inativo)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(containsString("inativo")));
        vender("venda-cli-4", 999_999L).andExpect(status().isNotFound());
        assertSaldo(produto, "10");
    }

    @Test
    void mesmaChaveComOutroClienteNaoEhReenvio() throws Exception {
        long maria = cliente("Maria");
        long joao = cliente("João");
        vender("venda-cli-5", maria).andExpect(status().isCreated());
        vender("venda-cli-5", maria).andExpect(status().isOk()); // reenvio: a mesma venda
        vender("venda-cli-5", joao).andExpect(status().isConflict());
        vender("venda-cli-5", null).andExpect(status().isConflict());
        assertSaldo(produto, "9");
    }

    @Test
    void historicoFiltraPorCliente() throws Exception {
        long maria = cliente("Maria");
        vender("venda-cli-6", maria).andExpect(status().isCreated());
        vender("venda-cli-7", null).andExpect(status().isCreated());
        mvc.perform(get("/api/vendas").param("clienteId", String.valueOf(maria)).with(ADMIN))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].clienteNome").value("Maria"));
        mvc.perform(get("/api/vendas").with(ADMIN)).andExpect(jsonPath("$.content.length()").value(2));
    }
}
