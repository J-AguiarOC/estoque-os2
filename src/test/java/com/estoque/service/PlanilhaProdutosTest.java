package com.estoque.service;

import com.estoque.exception.BusinessException;
import com.estoque.model.UnidadeMedida;
import com.estoque.service.PlanilhaProdutos.Leitura;
import com.estoque.service.PlanilhaProdutos.Linha;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Formato da planilha, sem banco. */
class PlanilhaProdutosTest {

    private static Leitura ler(String csv) {
        return PlanilhaProdutos.ler(csv.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void lePrecoNoFormatoBrasileiroEOsPadroes() {
        Leitura l = ler("sku;nome;preco_venda\npar-1;Parafuso;\"1.234,56\"\n");

        assertThat(l.erros()).isEmpty();
        Linha linha = l.linhas().getFirst();
        assertThat(linha.linha()).isEqualTo(2);
        assertThat(linha.produto().precoVenda()).isEqualByComparingTo("1234.56");
        assertThat(linha.produto().precoCusto()).isEqualByComparingTo("0");
        assertThat(linha.produto().unidade()).isEqualTo(UnidadeMedida.UN);
        assertThat(linha.produto().codigoBarras()).isNull();
        assertThat(linha.estoqueInicial()).isEqualByComparingTo("0");
    }

    @Test
    void cabecalhoComAcentoMaiusculasEOrdemLivreEColunaDesconhecidaIgnorada() {
        Leitura l = ler("Nome;Código de Barras;Preço Venda;SKU;Estoque Inicial;Unidade;Categoria\n"
                + "Arroz;07891234567895;R$ 25,90;ARZ;\"12,5\";kg;Mercearia\n");

        assertThat(l.erros()).isEmpty();
        assertThat(l.colunasIgnoradas()).containsExactly("Categoria");
        Linha linha = l.linhas().getFirst();
        assertThat(linha.produto().sku()).isEqualTo("ARZ");
        assertThat(linha.produto().codigoBarras()).isEqualTo("07891234567895");
        assertThat(linha.produto().precoVenda()).isEqualByComparingTo("25.90");
        assertThat(linha.produto().unidade()).isEqualTo(UnidadeMedida.KG);
        assertThat(linha.estoqueInicial()).isEqualByComparingTo("12.5");
    }

    @Test
    void numeros() {
        assertThat(PlanilhaProdutos.numero("12,5")).isEqualByComparingTo("12.5");
        assertThat(PlanilhaProdutos.numero("12.5")).isEqualByComparingTo("12.5");
        assertThat(PlanilhaProdutos.numero("1.234.567")).isEqualByComparingTo("1234567");
        assertThat(PlanilhaProdutos.numero("R$ 1.234,00")).isEqualByComparingTo("1234");
        for (String invalido : new String[] {"7,89E+12", "abc", "1,2,3", "12 reais"}) {
            assertThatThrownBy(() -> PlanilhaProdutos.numero(invalido)).isInstanceOf(NumberFormatException.class);
        }
    }

    /** O Excel pt-BR grava "1.000" numa célula com separador de milhar: é mil, não um (mesma regra da tela). */
    @Test
    void pontoSeguidoDeTresDigitosEhMilhar() {
        assertThat(PlanilhaProdutos.numero("1.000")).isEqualByComparingTo("1000");
        assertThat(PlanilhaProdutos.numero("R$ 12.500")).isEqualByComparingTo("12500");
        assertThat(PlanilhaProdutos.numero("0.250")).isEqualByComparingTo("0.25");
    }

    @Test
    void errosPorLinhaComONumeroDaLinhaDoArquivo() {
        Leitura l = ler("sku;nome;preco_venda;codigo_barras;unidade;estoque_inicial\n"
                + "A;Ok;10;;;\n"
                + ";Sem sku;10;;;\n"
                + "C;Preço ruim;dez;;;\n"
                + "D;Excel;10;7,89123E+12;;\n"
                + "E;Unidade;10;;XX;\n"
                + "F;Negativo;10;;;-1\n"
                + "G;Sem preço;;;;\n");

        assertThat(l.linhas()).extracting(Linha::linha).containsExactly(2);
        assertThat(l.erros()).extracting(PlanilhaProdutos.Erro::linha).containsExactly(3, 4, 5, 6, 7, 8);
        assertThat(l.erros().get(0).mensagem()).contains("sku vazio");
        assertThat(l.erros().get(1).mensagem()).contains("preco_venda inválido ('dez')");
        assertThat(l.erros().get(2).mensagem()).contains("Excel").contains("Texto");
        assertThat(l.erros().get(3).mensagem()).contains("unidade 'XX' inválida");
        assertThat(l.erros().get(4).mensagem()).contains("estoque_inicial não pode ser negativo");
        assertThat(l.erros().get(5).mensagem()).contains("preco_venda vazio");
    }

    @Test
    void faltaColunaObrigatoriaRepetidaOuArquivoSemProdutos() {
        assertThatThrownBy(() -> ler("sku;nome\nA;B")).isInstanceOf(BusinessException.class)
                .hasMessageContaining("preco_venda");
        assertThatThrownBy(() -> ler("sku;nome;preco;preco_venda\nA;B;1;2")).isInstanceOf(BusinessException.class)
                .hasMessageContaining("mais de uma vez");
        assertThatThrownBy(() -> ler("sku;nome;preco_venda\n")).isInstanceOf(BusinessException.class)
                .hasMessageContaining("só tem o cabeçalho");
        assertThatThrownBy(() -> ler("")).isInstanceOf(BusinessException.class);
    }

    @Test
    void limiteDeLinhas() {
        StringBuilder csv = new StringBuilder("sku;nome;preco_venda\n");
        for (int i = 0; i <= PlanilhaProdutos.MAXIMO_LINHAS; i++) {
            csv.append("S").append(i).append(";N;1\n");
        }
        assertThatThrownBy(() -> ler(csv.toString())).isInstanceOf(BusinessException.class)
                .hasMessageContaining("limite");
    }

    @Test
    void estoqueInicialSemValorEhZero() {
        assertThat(ler("sku;nome;preco_venda;estoque_inicial\nA;B;1;\n").linhas().getFirst().estoqueInicial())
                .isEqualByComparingTo(BigDecimal.ZERO);
    }
}
