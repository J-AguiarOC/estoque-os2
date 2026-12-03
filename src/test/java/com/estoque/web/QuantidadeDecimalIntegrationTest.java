package com.estoque.web;

import com.estoque.dto.ItemOrdemServicoRequest;
import com.estoque.dto.MovimentacaoResponse;
import com.estoque.dto.OrdemServicoRequest;
import com.estoque.dto.ProdutoRequest;
import com.estoque.exception.BusinessException;
import com.estoque.model.UnidadeMedida;
import com.estoque.service.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Produtos vendidos por peso/metro: quantidades com até 3 casas, ponta a ponta. */
@WithMockUser(roles = "ADMIN")
class QuantidadeDecimalIntegrationTest extends IntegrationTestBase {

    private Long produto(String sku, String custo, String venda, UnidadeMedida unidade) {
        return produtoService.criar(new ProdutoRequest(sku, "Produto " + sku, null,
                new BigDecimal(custo), new BigDecimal(venda), null, unidade)).id();
    }

    @Test
    void entradaESaidaFracionadasComValorArredondadoADuasCasas() {
        Long id = produto("FIO-1", "9.99", "20", UnidadeMedida.KG);

        entrada(id, "1.250");
        saida(id, "0.375", null);
        entrada(id, "0.333"); // 0,333 x 9,99 = 3,32667 -> 3,33

        assertSaldo(id, "1.208");
        MovimentacaoResponse ultima = estoqueService.historico(id, PageRequest.of(0, 1)).getContent().get(0);
        assertThat(ultima.quantidade()).hasToString("0.333");
        assertThat(ultima.valorTotal()).hasToString("3.33");
        assertThat(ultima.saldoApos()).hasToString("1.208");
    }

    @Test
    void osComItemFracionadoFinalizaEBaixaEstoque() {
        Long cabo = produto("CABO-1", "2", "5.50", UnidadeMedida.M);
        entrada(cabo, "10");

        Long os = ordemServicoService.criar(new OrdemServicoRequest("Maria", null, BigDecimal.ZERO,
                List.of(new ItemOrdemServicoRequest(cabo, new BigDecimal("2.5"), null)))).id();
        ordemServicoService.iniciar(os);
        var finalizada = ordemServicoService.finalizar(os, null);

        assertThat(finalizada.itens().get(0).quantidade()).hasToString("2.500");
        assertThat(finalizada.itens().get(0).unidade()).isEqualTo(UnidadeMedida.M);
        assertThat(finalizada.valorTotal()).isEqualByComparingTo("13.75"); // 2,5 x 5,50
        assertSaldo(cabo, "7.5");
    }

    @Test
    void osComFaltaFracionadaInformaQuantidadesComUnidade() {
        Long cabo = produto("CABO-1", "2", "5", UnidadeMedida.M);
        entrada(cabo, "2");
        Long os = ordemServicoService.criar(new OrdemServicoRequest("Maria", null, BigDecimal.ZERO,
                List.of(new ItemOrdemServicoRequest(cabo, new BigDecimal("2.5"), null)))).id();
        ordemServicoService.iniciar(os);

        assertThatThrownBy(() -> ordemServicoService.finalizar(os, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("disponível 2,000 M, necessário 2,500 M");
        assertSaldo(cabo, "2");
    }

    private void mudarUnidade(Long id, String sku, UnidadeMedida unidade) {
        produtoService.atualizar(id, new ProdutoRequest(sku, "Produto " + sku, null,
                new BigDecimal("1"), new BigDecimal("2"), null, unidade));
    }

    /** Auditoria #38: item de OS guardado em M não pode virar UN por baixo da OS. */
    @Test
    void unidadeDeProdutoUsadoEmOsNaoMuda() {
        Long cabo = produto("CABO-U", "2", "5", UnidadeMedida.M);
        entrada(cabo, "10");
        ordemServicoService.criar(new OrdemServicoRequest("Maria", null, BigDecimal.ZERO,
                List.of(new ItemOrdemServicoRequest(cabo, new BigDecimal("2"), null))));

        assertThatThrownBy(() -> mudarUnidade(cabo, "CABO-U", UnidadeMedida.UN))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("usado em OS");
    }

    /** Guarda da regra do #38: produto só com entradas continua podendo mudar de unidade. */
    @Test
    void unidadeDeProdutoSoComEntradasPodeMudar() {
        Long id = produto("UN-U", "1", "2", UnidadeMedida.UN);
        entrada(id, 5);

        mudarUnidade(id, "UN-U", UnidadeMedida.KG);

        assertThat(produtoService.buscar(id).unidade()).isEqualTo(UnidadeMedida.KG);
    }

    @Test
    void osRecusaFracaoEmProdutoUN() {
        Long id = produto("UN-1", "1", "2", UnidadeMedida.UN);
        assertThatThrownBy(() -> ordemServicoService.criar(new OrdemServicoRequest("Maria", null, null,
                List.of(new ItemOrdemServicoRequest(id, new BigDecimal("1.5"), null)))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("só aceita quantidade inteira");
    }

    @Test
    void apiAceitaDecimalERecusaMaisDeTresCasasComErroDeCampo() throws Exception {
        Long id = produto("FIO-1", "10", "20", UnidadeMedida.KG);

        mvc.perform(post("/api/produtos/{id}/movimentacoes", id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"ENTRADA\",\"quantidade\":1.2345}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.quantidade").exists());

        mvc.perform(post("/api/produtos/{id}/movimentacoes", id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"ENTRADA\",\"quantidade\":1.25}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.quantidade").value(1.25))
                .andExpect(jsonPath("$.saldoApos").value(1.25));

        mvc.perform(get("/api/produtos/{id}", id))
                .andExpect(jsonPath("$.unidade").value("KG"))
                .andExpect(jsonPath("$.quantidadeEstoque").value(1.25));
    }

    @Test
    void apiRecusaFracaoEmProdutoUNCom422() throws Exception {
        Long id = produto("UN-1", "1", "2", UnidadeMedida.UN);
        mvc.perform(post("/api/produtos/{id}/movimentacoes", id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"ENTRADA\",\"quantidade\":1.5}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(containsString("só aceita quantidade inteira")));
        assertSaldo(id, "0");
    }

    @Test
    void apiCriaProdutoComUnidadeEAtualizarSemUnidadeMantemAAtual() throws Exception {
        mvc.perform(post("/api/produtos").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"fio-1\",\"nome\":\"Fio\",\"precoCusto\":1,\"precoVenda\":2,"
                                + "\"unidade\":\"KG\",\"estoqueMinimo\":0.5}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.unidade").value("KG"))
                .andExpect(jsonPath("$.estoqueMinimo").value(0.5));
        Long id = produtoRepository.findAll().get(0).getId();

        mvc.perform(put("/api/produtos/{id}", id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"fio-1\",\"nome\":\"Fio fino\",\"precoCusto\":1,\"precoVenda\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unidade").value("KG"));
    }

    @Test
    void apiRecusaUnidadeInexistenteCom400() throws Exception {
        mvc.perform(post("/api/produtos").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"x\",\"nome\":\"X\",\"precoCusto\":1,\"precoVenda\":2,\"unidade\":\"TON\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void csvDoValorDoEstoqueTemUnidadeEQuantidadeComVirgula() throws Exception {
        Long id = produto("FIO-1", "10", "20", UnidadeMedida.KG);
        entrada(id, "1.25");

        String csv = mvc.perform(get("/api/relatorios/estoque/valor/csv"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(csv).contains("SKU;Produto;Unidade;Quantidade;");
        assertThat(csv).contains("FIO-1;Produto FIO-1;KG;1,250;10,00;20,00;12,50;25,00");
    }
}
