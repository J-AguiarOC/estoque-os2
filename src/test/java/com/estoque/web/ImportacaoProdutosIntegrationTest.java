package com.estoque.web;

import com.estoque.model.OrigemMovimentacao;
import com.estoque.model.Produto;
import com.estoque.model.TipoMovimentacao;
import com.estoque.service.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.ResultActions;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Carga de produtos por planilha CSV. */
@WithMockUser(username = "estoquista", roles = "ESTOQUE")
class ImportacaoProdutosIntegrationTest extends IntegrationTestBase {

    private static final String CABECALHO =
            "sku;nome;codigo_barras;preco_custo;preco_venda;estoque_inicial;estoque_minimo;unidade;descricao\r\n";

    private ResultActions enviar(String csv, boolean simular) throws Exception {
        return mvc.perform(post("/api/produtos/importacao").param("simular", String.valueOf(simular))
                .contentType(MediaType.parseMediaType("text/csv"))
                .content(("﻿" + csv).getBytes(StandardCharsets.UTF_8)));
    }

    private Produto produto(String sku) {
        return produtoRepository.findAll().stream().filter(p -> p.getSku().equals(sku)).findFirst().orElseThrow();
    }

    @Test
    void simularConfereENaoGrava() throws Exception {
        enviar(CABECALHO + "par-1;Parafuso;7891234567895;\"0,10\";\"0,25\";100;10;UN;Zincado\r\n", true)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.simulacao").value(true))
                .andExpect(jsonPath("$.linhas").value(1))
                .andExpect(jsonPath("$.validas").value(1))
                .andExpect(jsonPath("$.importados").value(0))
                .andExpect(jsonPath("$.totalErros").value(0))
                .andExpect(jsonPath("$.previa[0].sku").value("PAR-1"))
                .andExpect(jsonPath("$.previa[0].estoqueInicial").value(100));

        assertThat(produtoRepository.count()).isZero();
    }

    @Test
    void importaCriaProdutosEDaEntradaDoEstoqueInicialComHistorico() throws Exception {
        enviar(CABECALHO
                + "par-1;Parafuso;7891234567895;\"0,10\";\"0,25\";100;10;UN;Zincado\r\n"
                + "ARZ;Arroz a granel;;\"4,00\";\"6,50\";\"12,5\";;KG;\r\n"
                + "SEM;Sem estoque;;;\"9,90\";;;;\r\n", false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.simulacao").value(false))
                .andExpect(jsonPath("$.importados").value(3));

        Produto par = produto("PAR-1");
        assertThat(par.getCodigoBarras()).isEqualTo("7891234567895");
        assertThat(par.getPrecoVenda()).isEqualByComparingTo("0.25");
        assertThat(par.getEstoqueMinimo()).isEqualByComparingTo("10");
        assertSaldo(par.getId(), "100");
        assertSaldo(produto("ARZ").getId(), "12.5");
        assertSaldo(produto("SEM").getId(), "0");
        assertThat(produto("SEM").getPrecoCusto()).isEqualByComparingTo("0");

        var movs = movimentacaoRepository.findAll();
        assertThat(movs).hasSize(2); // produto sem estoque inicial não gera movimentação
        var mov = movs.stream().filter(m -> m.getProduto().getId().equals(par.getId())).findFirst().orElseThrow();
        assertThat(mov.getTipo()).isEqualTo(TipoMovimentacao.ENTRADA);
        assertThat(mov.getOrigem()).isEqualTo(OrigemMovimentacao.MANUAL);
        assertThat(mov.getObservacao()).isEqualTo("Importação de planilha");
        assertThat(mov.getPrecoUnitario()).isEqualByComparingTo("0.10");
    }

    /** Escopo 4.1: caixa e pacote. São inteiros, como UN, e passam pelo CHECK do banco. */
    @Test
    void caixaEPacoteSaoUnidadesInteiras() throws Exception {
        enviar(CABECALHO + "CX1;Caixa de parafusos;;;30;3;;cx;\r\n" + "PC1;Pacote de buchas;;;5;10;;PCT;\r\n", false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.importados").value(2));
        assertSaldo(produto("CX1").getId(), "3");
        assertSaldo(produto("PC1").getId(), "10");

        enviar(CABECALHO + "CX2;Meia caixa;;;30;\"1,5\";;CX;\r\n" + "PC2;Meio pacote;;;5;\"0,5\";;PCT;\r\n", true)
                .andExpect(jsonPath("$.totalErros").value(2))
                .andExpect(jsonPath("$.erros[0].mensagem").value(containsString("só aceita quantidade inteira")));
    }

    @Test
    void tudoOuNadaUmaLinhaRuimNaoDeixaNenhumaEntrar() throws Exception {
        enviar(CABECALHO
                + "A;Bom;;;1;5;;;\r\n"
                + "B;Ruim;;;1;\"1,5\";;UN;\r\n", false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.importados").value(0))
                .andExpect(jsonPath("$.validas").value(1))
                .andExpect(jsonPath("$.totalErros").value(1))
                .andExpect(jsonPath("$.erros[0].linha").value(3))
                .andExpect(jsonPath("$.erros[0].mensagem").value(containsString("só aceita quantidade inteira")));

        assertThat(produtoRepository.count()).isZero();
        assertThat(movimentacaoRepository.count()).isZero();
    }

    @Test
    void skuECodigoRepetidosNoArquivoOuJaCadastradosSaoErroDaLinha() throws Exception {
        produto("EXIST", "1", "2", 0);
        Long comCodigo = produto("COD", "1", "2", 0);
        jdbc.update("UPDATE produtos SET codigo_barras = '78912345' WHERE id = ?", comCodigo);

        enviar(CABECALHO
                + "exist;Já existe;;;1;;;;\r\n"
                + "N1;Novo;78912345;;1;;;;\r\n"
                + "N2;Novo 2;7891234567895;;1;;;;\r\n"
                + "n2;Repetido;7891234567895;;1;;;;\r\n", true)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.validas").value(1))
                .andExpect(jsonPath("$.totalErros").value(3))
                .andExpect(jsonPath("$.erros[0].linha").value(2))
                .andExpect(jsonPath("$.erros[0].mensagem").value(containsString("sku EXIST já cadastrado")))
                .andExpect(jsonPath("$.erros[1].mensagem").value(containsString("78912345 já cadastrado")))
                .andExpect(jsonPath("$.erros[2].linha").value(5))
                .andExpect(jsonPath("$.erros[2].mensagem").value(containsString("sku N2 repetido (já na linha 4)")))
                .andExpect(jsonPath("$.erros[2].mensagem").value(containsString("codigo_barras 7891234567895 repetido")));
    }

    @Test
    void validacaoDoCadastroValeParaAPlanilha() throws Exception {
        String nomeLongo = "x".repeat(121);
        enviar(CABECALHO + "A;" + nomeLongo + ";;;\"12345678901,00\";;;;\r\n", true)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.erros[0].mensagem").value(containsString("nome")))
                .andExpect(jsonPath("$.erros[0].mensagem").value(containsString("preco_venda")));
    }

    @Test
    void arquivoSemColunaObrigatoriaDa422() throws Exception {
        enviar("sku;nome\r\nA;B\r\n", true)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(containsString("preco_venda")));
    }

    @Test
    void arquivoGrandeDemaisDa422() throws Exception {
        byte[] grande = new byte[ProdutoController.TAMANHO_MAXIMO_IMPORTACAO + 1];
        mvc.perform(post("/api/produtos/importacao").contentType(MediaType.parseMediaType("text/csv")).content(grande))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(containsString("2 MB")));
    }

    @Test
    @WithMockUser(roles = "VENDAS")
    void vendasNaoImporta() throws Exception {
        enviar(CABECALHO + "A;B;;;1;;;;\r\n", false).andExpect(status().isForbidden());
    }
}
