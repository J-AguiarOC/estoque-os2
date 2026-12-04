package com.estoque.web;

import com.estoque.service.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;

import java.time.LocalDate;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WithMockUser(roles = "ADMIN")
class ApiIntegrationTest extends IntegrationTestBase {

    private static final String PRODUTO_VALIDO =
            "{\"sku\":\"abc-1\",\"nome\":\"Filtro\",\"precoCusto\":10,\"precoVenda\":25,\"estoqueMinimo\":2}";

    @Test
    void criarProdutoRetorna201ComLocationENormalizaSku() throws Exception {
        mvc.perform(post("/api/produtos").contentType(MediaType.APPLICATION_JSON).content(PRODUTO_VALIDO))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/produtos/")))
                .andExpect(jsonPath("$.sku").value("ABC-1"))
                .andExpect(jsonPath("$.quantidadeEstoque").value(0));
    }

    @Test
    void validacaoRetorna400ComErrosPorCampo() throws Exception {
        mvc.perform(post("/api/produtos").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"\",\"nome\":\"\",\"precoCusto\":-1,\"precoVenda\":1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.sku").exists())
                .andExpect(jsonPath("$.erros.nome").exists())
                .andExpect(jsonPath("$.erros.precoCusto").exists());
    }

    @Test
    void skuDuplicadoRetorna409() throws Exception {
        mvc.perform(post("/api/produtos").contentType(MediaType.APPLICATION_JSON).content(PRODUTO_VALIDO))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/produtos").contentType(MediaType.APPLICATION_JSON).content(PRODUTO_VALIDO))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("ABC-1")));
    }

    @Test
    void produtoInexistenteRetorna404() throws Exception {
        mvc.perform(get("/api/produtos/999999")).andExpect(status().isNotFound());
    }

    @Test
    void saidaMaiorQueOEstoqueRetorna422() throws Exception {
        Long id = produto("A-1", "10", "20", 2);

        mvc.perform(post("/api/produtos/{id}/movimentacoes", id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"SAIDA\",\"quantidade\":3}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(containsString("Estoque insuficiente")));

        mvc.perform(post("/api/produtos/{id}/movimentacoes", id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"SAIDA\",\"quantidade\":2}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.saldoApos").value(0));
    }

    @Test
    void listagemEhPaginadaEFiltraPorTexto() throws Exception {
        produto("FIL-1", "1", "2", 0);
        produto("PNE-1", "1", "2", 0);

        mvc.perform(get("/api/produtos").param("q", "fil"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].sku").value("FIL-1"))
                .andExpect(jsonPath("$.page.totalElements").value(1));
    }

    /** AUDITORIA #22: % e _ digitados são texto, não curinga do LIKE. */
    @Test
    void buscaDeProdutoTrataCuringasComoTexto() throws Exception {
        produtoService.criar(new com.estoque.dto.ProdutoRequest("ABR-1", "Abraçadeira 10%", null,
                new java.math.BigDecimal("1"), new java.math.BigDecimal("2"), null, null));
        produtoService.criar(new com.estoque.dto.ProdutoRequest("ARR-1", "Arruela 100", null,
                new java.math.BigDecimal("1"), new java.math.BigDecimal("2"), null, null));

        mvc.perform(get("/api/produtos").param("q", "10%"))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].sku").value("ABR-1"));
        mvc.perform(get("/api/produtos").param("q", "_")).andExpect(jsonPath("$.content.length()").value(0));
    }

    @Test
    void inativoSaiDaListaSoVoltaComOFiltroEPodeSerReativado() throws Exception {
        Long id = produto("INA-1", "1", "2", 0);
        mvc.perform(delete("/api/produtos/{id}", id)).andExpect(status().isNoContent());

        mvc.perform(get("/api/produtos").param("q", "INA"))
                .andExpect(jsonPath("$.content.length()").value(0));
        mvc.perform(get("/api/produtos").param("q", "INA").param("inativos", "true"))
                .andExpect(jsonPath("$.content[0].sku").value("INA-1"))
                .andExpect(jsonPath("$.content[0].ativo").value(false));

        mvc.perform(post("/api/produtos/{id}/reativar", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ativo").value(true));
        mvc.perform(get("/api/produtos").param("q", "INA"))
                .andExpect(jsonPath("$.content[0].sku").value("INA-1"));
    }

    @Test
    @WithMockUser(roles = "VENDAS")
    void soAdminEEstoqueReativamProduto() throws Exception {
        Long id = produto("INA-2", "1", "2", 0);
        mvc.perform(post("/api/produtos/{id}/reativar", id)).andExpect(status().isForbidden());
    }

    @Test
    void deleteInativaSoSemEstoque() throws Exception {
        Long comEstoque = produto("A-1", "1", "2", 3);
        Long semEstoque = produto("A-2", "1", "2", 0);

        mvc.perform(delete("/api/produtos/{id}", comEstoque)).andExpect(status().isUnprocessableEntity());
        mvc.perform(delete("/api/produtos/{id}", semEstoque)).andExpect(status().isNoContent());
        mvc.perform(get("/api/produtos/{id}", semEstoque)).andExpect(jsonPath("$.ativo").value(false));
    }

    @Test
    void relatorioDeBaixoEstoqueEValorEmEstoque() throws Exception {
        Long id = produto("A-1", "10", "25", 4);
        mvc.perform(post("/api/produtos").contentType(MediaType.APPLICATION_JSON)
                .content("{\"sku\":\"B-1\",\"nome\":\"Mínimo 5\",\"precoCusto\":1,\"precoVenda\":2,\"estoqueMinimo\":5}"))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/relatorios/baixo-estoque"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].sku").value("B-1")); // A-1 tem mínimo 0 e saldo 4

        mvc.perform(get("/api/relatorios/estoque/valor"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCusto").value(40.0))
                .andExpect(jsonPath("$.totalVenda").value(100.0))
                .andExpect(jsonPath("$.margemPotencial").value(60.0))
                .andExpect(jsonPath("$.itens.length()").value(1));
    }

    @Test
    void curvaAbcClassificaPeloValorDasSaidasDoPeriodo() throws Exception {
        Long p1 = produto("P1", "1", "100", 10);
        Long p2 = produto("P2", "1", "50", 10);
        Long p3 = produto("P3", "1", "10", 10);
        saida(p1, 10, null); // 1000
        saida(p2, 10, null); //  500
        saida(p3, 10, null); //  100   total 1600
        // de ontem a amanhã: não falha se a meia-noite passar entre a gravação e a consulta (AUDITORIA #34)
        LocalDate hoje = LocalDate.now();
        mvc.perform(get("/api/relatorios/curva-abc").param("inicio", hoje.minusDays(1).toString())
                        .param("fim", hoje.plusDays(1).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1600.0))
                .andExpect(jsonPath("$.itens[0].sku").value("P1"))
                .andExpect(jsonPath("$.itens[0].classe").value("A"))
                .andExpect(jsonPath("$.itens[0].percentualAcumulado").value(62.5))
                .andExpect(jsonPath("$.itens[1].classe").value("A")) // começa em 62,5% (< 80%)
                .andExpect(jsonPath("$.itens[1].percentualAcumulado").value(93.75))
                .andExpect(jsonPath("$.itens[2].classe").value("B")); // começa em 93,75% (< 95%)

        mvc.perform(get("/api/relatorios/curva-abc/csv").param("inicio", hoje.minusDays(1).toString())
                        .param("fim", hoje.plusDays(1).toString()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", startsWith("text/csv")))
                .andExpect(header().string("Content-Disposition", containsString("curva-abc.csv")))
                .andExpect(content().string(containsString("SKU;Produto")));
    }

    /** #25: a Curva ABC não agrega a tabela inteira de uma vez. */
    @Test
    void curvaAbcComMaisDeUmAnoRetorna422() throws Exception {
        mvc.perform(get("/api/relatorios/curva-abc").param("inicio", "2024-01-01").param("fim", "2026-01-01"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(containsString("366")));
    }

    @Test
    void curvaAbcComDatasInvertidasRetorna422() throws Exception {
        mvc.perform(get("/api/relatorios/curva-abc").param("inicio", "2026-02-01").param("fim", "2026-01-01"))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void fluxoDeOrdemDeServicoPelaApi() throws Exception {
        Long p1 = produto("P-1", "50", "100", 5);

        String corpo = "{\"cliente\":\"Maria\",\"valorMaoDeObra\":80,\"itens\":[{\"produtoId\":" + p1 + ",\"quantidade\":2}]}";
        String resposta = mvc.perform(post("/api/ordens-servico").contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ABERTA"))
                .andExpect(jsonPath("$.valorTotal").value(280.0))
                .andReturn().getResponse().getContentAsString();
        Number id = com.jayway.jsonpath.JsonPath.read(resposta, "$.id");

        // finalizar direto da ABERTA não é permitido
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .patch("/api/ordens-servico/{id}/finalizar", id))
                .andExpect(status().isUnprocessableEntity());

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .patch("/api/ordens-servico/{id}/iniciar", id)).andExpect(status().isOk());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .patch("/api/ordens-servico/{id}/finalizar", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FINALIZADA"));

        mvc.perform(get("/api/produtos/{id}", p1)).andExpect(jsonPath("$.quantidadeEstoque").value(3));
        mvc.perform(get("/api/ordens-servico").param("status", "FINALIZADA"))
                .andExpect(jsonPath("$.content.length()").value(1));
    }
}
