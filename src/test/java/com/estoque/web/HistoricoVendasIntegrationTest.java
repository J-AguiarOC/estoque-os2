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

import java.time.LocalDate;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** GET /api/vendas: filtros, ordem e quem vê o quê. */
class HistoricoVendasIntegrationTest extends IntegrationTestBase {

    private static final String SENHA = "Balcao2026x";
    private static final RequestPostProcessor ADMIN = httpBasic("admin", "admin123");
    private static final RequestPostProcessor OP1 = httpBasic("op1", SENHA);
    private static final RequestPostProcessor OP2 = httpBasic("op2", SENHA);
    private static final RequestPostProcessor VENDEDOR = httpBasic("vendedor1", SENHA);
    private static final RequestPostProcessor ESTOQUISTA = httpBasic("estoque1", SENHA);

    @Autowired UsuarioRepository usuarios;
    @Autowired PasswordEncoder encoder;
    @Autowired ObjectMapper json;

    private long produto;
    private long caixaOp1;

    @BeforeEach
    void preparar() throws Exception {
        String hash = encoder.encode(SENHA);
        usuarios.save(new Usuario("op1", "Operador 1", hash, Perfil.CAIXA));
        usuarios.save(new Usuario("op2", "Operador 2", hash, Perfil.CAIXA));
        usuarios.save(new Usuario("vendedor1", "Vendedor", hash, Perfil.VENDAS));
        usuarios.save(new Usuario("estoque1", "Estoquista", hash, Perfil.ESTOQUE));
        produto = produto("PAR-1", "1.00", "10.00", 100);
        caixaOp1 = abrirCaixa(OP1);
        abrirCaixa(OP2);
        vender(OP1, "venda-op1-a", 1); // nº 1
        vender(OP2, "venda-op2-a", 2); // nº 2
        vender(OP1, "venda-op1-b", 3); // nº 3
    }

    private long abrirCaixa(RequestPostProcessor quem) throws Exception {
        String corpo = mvc.perform(post("/api/caixas/abrir").with(quem).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fundoTroco\":50}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(corpo).get("id").asLong();
    }

    private void vender(RequestPostProcessor quem, String chave, int quantidade) throws Exception {
        mvc.perform(post("/api/vendas").with(quem).header("Idempotency-Key", chave)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"itens\":[{\"produtoId\":%d,\"quantidade\":%d}],\"pagamentos\":[{\"forma\":\"PIX\",\"valor\":%d}]}"
                                .formatted(produto, quantidade, quantidade * 10)))
                .andExpect(status().isCreated());
    }

    @Test
    void adminVeTodasAsVendasMaisRecentesPrimeiro() throws Exception {
        mvc.perform(get("/api/vendas").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(3))
                .andExpect(jsonPath("$.content[*].numero", contains(3, 2, 1)))
                .andExpect(jsonPath("$.content[0].operador").value("op1"))
                .andExpect(jsonPath("$.content[0].total").value(30.00))
                .andExpect(jsonPath("$.content[0].status").value("CONCLUIDA"))
                .andExpect(jsonPath("$.content[0].valorDevolvido").value(0))
                // resumo: sem itens nem pagamentos
                .andExpect(jsonPath("$.content[0]", not(hasKey("itens"))));
    }

    @Test
    void caixaVeSoAsPropriasMesmoPedindoOutroOperador() throws Exception {
        mvc.perform(get("/api/vendas").with(OP1).param("operador", "op2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].numero", contains(3, 1)));
        mvc.perform(get("/api/vendas").with(OP2))
                .andExpect(jsonPath("$.content[*].numero", contains(2)));
    }

    @Test
    void vendasFiltraPorOperador() throws Exception {
        mvc.perform(get("/api/vendas").with(VENDEDOR).param("operador", "op2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].numero", contains(2)));
    }

    @Test
    void estoqueNaoAcessaOHistorico() throws Exception {
        mvc.perform(get("/api/vendas").with(ESTOQUISTA)).andExpect(status().isForbidden());
    }

    @Test
    void filtraPorNumeroCaixaEStatus() throws Exception {
        mvc.perform(get("/api/vendas").with(ADMIN).param("numero", "2"))
                .andExpect(jsonPath("$.content[*].numero", contains(2)));
        mvc.perform(get("/api/vendas").with(ADMIN).param("caixaId", String.valueOf(caixaOp1)))
                .andExpect(jsonPath("$.content[*].numero", contains(3, 1)));

        long id = json.readTree(mvc.perform(get("/api/vendas").with(ADMIN).param("numero", "1"))
                .andReturn().getResponse().getContentAsString()).at("/content/0/id").asLong();
        mvc.perform(post("/api/vendas/{id}/cancelar", id).with(ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"Teste\",\"reembolsos\":[{\"forma\":\"PIX\",\"valor\":10}]}"))
                .andExpect(status().isOk());

        mvc.perform(get("/api/vendas").with(ADMIN).param("status", "CANCELADA"))
                .andExpect(jsonPath("$.content[*].numero", contains(1)))
                .andExpect(jsonPath("$.content[0].valorDevolvido").value(10.00));
    }

    @Test
    void filtraPorPeriodoEmDiasInteiros() throws Exception {
        String hoje = LocalDate.now().toString();
        String ontem = LocalDate.now().minusDays(1).toString();
        mvc.perform(get("/api/vendas").with(ADMIN).param("de", hoje).param("ate", hoje))
                .andExpect(jsonPath("$.page.totalElements").value(3));
        mvc.perform(get("/api/vendas").with(ADMIN).param("ate", ontem))
                .andExpect(jsonPath("$.page.totalElements").value(0));
        mvc.perform(get("/api/vendas").with(ADMIN).param("de", hoje))
                .andExpect(jsonPath("$.page.totalElements").value(3));
    }

    @Test
    void periodoInvertidoDa400() throws Exception {
        mvc.perform(get("/api/vendas").with(ADMIN).param("de", "2026-12-02").param("ate", "2026-12-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.de").exists());
    }

    @Test
    void paginaEIgnoraOSort() throws Exception {
        mvc.perform(get("/api/vendas").with(ADMIN).param("size", "2").param("page", "1").param("sort", "total"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].numero", contains(1)))
                .andExpect(jsonPath("$.page.totalPages").value(2));
    }
}
