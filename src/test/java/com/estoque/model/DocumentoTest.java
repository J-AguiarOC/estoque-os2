package com.estoque.model;

import com.estoque.exception.CampoInvalidoException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DocumentoTest {

    @Test
    void cpfComOuSemPontuacaoFicaSoComDigitos() {
        assertThat(Documento.normalizar("529.982.247-25")).isEqualTo("52998224725");
        assertThat(Documento.normalizar(" 11144477735 ")).isEqualTo("11144477735");
    }

    @Test
    void cnpjNumericoEAlfanumerico() {
        assertThat(Documento.normalizar("11.222.333/0001-81")).isEqualTo("11222333000181");
        // exemplo da Receita para o CNPJ alfanumérico (a partir de 07/2026); minúsculas viram maiúsculas
        assertThat(Documento.normalizar("12.abc.345/01de-35")).isEqualTo("12ABC34501DE35");
    }

    /**
     * #58: só A-Z e a-z contam como letra. O {@code toUpperCase} transforma o i sem ponto (ı) em I e o s longo
     * (ſ) em S; sem a correção, "12ſıc34501de14" passava como o CNPJ válido 12SIC34501DE14.
     */
    @Test
    void letraForaDoAsciiNaoViraLetraDeCnpj() {
        assertThat(Documento.normalizar("12.sic.345/01de-14")).isEqualTo("12SIC34501DE14");
        assertThatThrownBy(() -> Documento.normalizar("12.ſıc.345/01de-14"))
                .isInstanceOf(CampoInvalidoException.class)
                .hasMessageContaining("Informe um CPF");
        assertThat(Documento.semPontuacao("12.ſıc")).isEqualTo("12ſıC");
    }

    @Test
    void vazioViraNulo() {
        assertThat(Documento.normalizar(null)).isNull();
        assertThat(Documento.normalizar("   ")).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"529.982.247-24", "111.111.111-11", "000.000.000-00"})
    void cpfInvalidoERecusado(String cpf) {
        assertThatThrownBy(() -> Documento.normalizar(cpf))
                .isInstanceOf(CampoInvalidoException.class)
                .hasMessageContaining("CPF inválido");
    }

    @ParameterizedTest
    @ValueSource(strings = {"11.222.333/0001-82", "12.ABC.345/01DE-36", "11.111.111/1111-11"})
    void cnpjInvalidoERecusado(String cnpj) {
        assertThatThrownBy(() -> Documento.normalizar(cnpj))
                .isInstanceOf(CampoInvalidoException.class)
                .hasMessageContaining("CNPJ inválido");
    }

    @ParameterizedTest
    @ValueSource(strings = {"123", "5299822472", "1122233300018", "12ABC34501DEAB", "ABC.DEF.GHI-JK"})
    void tamanhoOuFormatoErrado(String documento) {
        assertThatThrownBy(() -> Documento.normalizar(documento))
                .isInstanceOf(CampoInvalidoException.class)
                .hasMessageContaining("Informe um CPF");
    }

    @Test
    void clienteGuardaEmailEmMinusculasEVaziosComoNulo() {
        Cliente c = new Cliente("  Maria  ", "", " ", " Maria@Exemplo.COM ");
        assertThat(c.getNome()).isEqualTo("Maria");
        assertThat(c.getDocumento()).isNull();
        assertThat(c.getTelefone()).isNull();
        assertThat(c.getEmail()).isEqualTo("maria@exemplo.com");
    }

    @Test
    void mascaraMostraSoOMeioDoCpfEARaizDoCnpj() {
        assertThat(Documento.mascarar("52998224725")).isEqualTo("***982247**");
        assertThat(Documento.mascarar("11222333000181")).isEqualTo("**222333******");
        assertThat(Documento.mascarar(null)).isNull();
        assertThat(Documento.mascarado("***982247**")).isTrue();
        assertThat(Documento.mascarado("52998224725")).isFalse();
    }
}
