package com.estoque.util;

import com.estoque.exception.BusinessException;
import com.estoque.util.CsvLeitor.Registro;
import org.junit.jupiter.api.Test;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CsvLeitorTest {

    @Test
    void separadorPontoEVirgulaComAspasEQuebraDeLinhaDentroDaCelula() {
        List<Registro> r = CsvLeitor.ler("sku;nome\r\nA-1;\"Parafuso; 3\"\"\"\r\nB-2;\"duas\nlinhas\"\r\nC-3;fim\r\n");

        assertThat(r).hasSize(4);
        assertThat(r.get(1).celulas()).containsExactly("A-1", "Parafuso; 3\"");
        assertThat(r.get(2).celulas()).containsExactly("B-2", "duas\nlinhas");
        assertThat(r.get(3).linha()).isEqualTo(5); // a célula da linha 3 ocupou duas linhas do arquivo
    }

    @Test
    void separadorVirgulaQuandoOCabecalhoNaoTemPontoEVirgula() {
        List<Registro> r = CsvLeitor.ler("sku,nome,preco\nA,\"Cabo, 2m\",\"12,50\"");

        assertThat(r.get(1).celulas()).containsExactly("A", "Cabo, 2m", "12,50");
    }

    @Test
    void pulaLinhasVaziasEAsDeSoSeparadoresMantendoONumeroDaLinha() {
        List<Registro> r = CsvLeitor.ler("sku;nome\n\n;;\nA;Um\n");

        assertThat(r).extracting(Registro::linha).containsExactly(1, 4);
    }

    @Test
    void ultimaLinhaSemQuebraEUltimaCelulaVazia() {
        List<Registro> r = CsvLeitor.ler("a;b;c\n1;2;");

        assertThat(r.get(1).celulas()).containsExactly("1", "2", "");
    }

    @Test
    void utf8ComBomSemBomEWindows1252DoExcel() {
        String texto = "nome\nCanção ç";
        byte[] comBom = ("﻿" + texto).getBytes(StandardCharsets.UTF_8);
        byte[] semBom = texto.getBytes(StandardCharsets.UTF_8);
        byte[] ansi = texto.getBytes(Charset.forName("windows-1252"));

        for (byte[] bytes : List.of(comBom, semBom, ansi)) {
            assertThat(CsvLeitor.ler(bytes).get(0).celulas()).containsExactly("nome");
            assertThat(CsvLeitor.ler(bytes).get(1).celulas()).containsExactly("Canção ç");
        }
    }

    @Test
    void aspasSemFechamentoDa422ComALinha() {
        assertThatThrownBy(() -> CsvLeitor.ler("a;b\n1;\"aberta\n2;3"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("linha 2");
    }
}
