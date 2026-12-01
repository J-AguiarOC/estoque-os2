package com.estoque.web;

import com.estoque.dto.ProdutoRequest;
import com.estoque.model.Perfil;
import com.estoque.model.Usuario;
import com.estoque.repository.UsuarioRepository;
import com.estoque.service.IntegrationTestBase;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Preço de custo só aparece para ADMIN e ESTOQUE (escopo do PDV, seção 5). */
class VisibilidadeCustoIntegrationTest extends IntegrationTestBase {

    @Autowired UsuarioRepository usuarios;
    @Autowired PasswordEncoder encoder;
    @Autowired ObjectMapper objectMapper;

    private Long id;

    @BeforeEach
    void dados() {
        // mínimo 5 e saldo 3: aparece também no relatório de baixo estoque
        id = produtoService.criar(new ProdutoRequest("CUSTO-1", "Produto CUSTO-1", null,
                new BigDecimal("10.00"), new BigDecimal("25.00"), new BigDecimal("5"), null)).id();
        entrada(id, 3); // ENTRADA a preço de custo
    }

    @Test
    @WithMockUser(roles = "VENDAS")
    void vendasNaoVeCustoEmNenhumaConsultaDeProduto() throws Exception {
        mvc.perform(get("/api/produtos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].precoVenda").value(25.00))
                .andExpect(jsonPath("$.content[0].precoCusto").doesNotExist());
        mvc.perform(get("/api/produtos/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.precoVenda").value(25.00))
                .andExpect(jsonPath("$.precoCusto").doesNotExist());
        mvc.perform(get("/api/relatorios/baixo-estoque"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].sku").value("CUSTO-1"))
                .andExpect(jsonPath("$[0].precoCusto").doesNotExist());
    }

    @Test
    @WithMockUser(roles = "VENDAS")
    void vendasNaoVeValoresDasMovimentacoes() throws Exception {
        mvc.perform(get("/api/produtos/{id}/movimentacoes", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].tipo").value("ENTRADA"))
                .andExpect(jsonPath("$.content[0].quantidade").value(3))
                .andExpect(jsonPath("$.content[0].precoUnitario").doesNotExist())
                .andExpect(jsonPath("$.content[0].valorTotal").doesNotExist());
    }

    @Test
    @WithMockUser(roles = "ESTOQUE")
    void estoqueVeCustoEValoresDasMovimentacoes() throws Exception {
        mvc.perform(get("/api/produtos/{id}", id))
                .andExpect(jsonPath("$.precoCusto").value(10.00));
        mvc.perform(get("/api/produtos/{id}/movimentacoes", id))
                .andExpect(jsonPath("$.content[0].precoUnitario").value(10.00))
                .andExpect(jsonPath("$.content[0].valorTotal").value(30.00));
    }

    @Test
    void adminVeCusto() throws Exception {
        mvc.perform(get("/api/produtos/{id}", id).with(httpBasic("admin", "admin123")))
                .andExpect(jsonPath("$.precoCusto").value(10.00));
    }

    /**
     * Lista branca: um perfil novo (o CAIXA da etapa 4) já nasce sem ver o custo.
     * O CAIXA ainda não tem rotas no SecurityConfig, então o teste vai direto ao ObjectMapper da aplicação.
     */
    @Test
    @WithMockUser(roles = "CAIXA")
    void perfilForaDaListaBrancaNaoVeCusto() throws Exception {
        String json = objectMapper.writeValueAsString(produtoService.buscar(id));

        assertThat(json).contains("\"precoVenda\"").doesNotContain("precoCusto");
    }

    /** Caminho real de login (UsuarioDetailsService), sem @WithMockUser. */
    @Test
    void usuarioVendasRealNaoVeCusto() throws Exception {
        usuarios.save(new Usuario("vendedor1", "Vendedor", encoder.encode("Balcao2026x"), Perfil.VENDAS));

        mvc.perform(get("/api/produtos/{id}", id).with(httpBasic("vendedor1", "Balcao2026x")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.precoCusto").doesNotExist());
    }
}
