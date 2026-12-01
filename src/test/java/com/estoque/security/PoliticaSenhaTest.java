package com.estoque.security;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PoliticaSenhaTest {

    @Test
    void senhaForteNaoTemViolacoes() {
        assertThat(PoliticaSenha.violacoes("Balcao2026x", "maria")).isEmpty();
    }

    @Test
    void exigeMinimoDeDezCaracteres() {
        assertThat(PoliticaSenha.violacoes("Abc12345x", null)).containsExactly("mínimo de 10 caracteres");
    }

    @Test
    void exigeMinusculaMaiusculaENumero() {
        assertThat(PoliticaSenha.violacoes("BALCAO2026X", null)).containsExactly("pelo menos uma letra minúscula");
        assertThat(PoliticaSenha.violacoes("balcao2026x", null)).containsExactly("pelo menos uma letra maiúscula");
        assertThat(PoliticaSenha.violacoes("BalcaoBalcao", null)).containsExactly("pelo menos um número");
    }

    @Test
    void recusaSenhaComumSemDiferenciarMaiusculas() {
        assertThat(PoliticaSenha.violacoes("Admin12345", null)).containsExactly("senha muito comum");
        assertThat(PoliticaSenha.violacoes("Senha@1234", null)).containsExactly("senha muito comum");
    }

    @Test
    void recusaSenhaQueContemOLogin() {
        assertThat(PoliticaSenha.violacoes("Maria2026xy", "maria")).containsExactly("não pode conter o login");
    }

    /** BCrypt só aceita 72 bytes; 37 letras acentuadas = 74 bytes, mesmo com menos de 72 caracteres. */
    @Test
    void limiteEmBytesContaAcentosComoDois() {
        String acentuada = "Á1" + "ã".repeat(35); // 37 caracteres, 74 bytes
        assertThat(PoliticaSenha.violacoes(acentuada, null))
                .containsExactly("máximo de 72 bytes (letras acentuadas contam 2)");

        String noLimite = "A1" + "a".repeat(70); // 72 bytes
        assertThat(PoliticaSenha.violacoes(noLimite, null)).isEmpty();
    }

    @Test
    void senhaVaziaOuNula() {
        assertThat(PoliticaSenha.violacoes(null, null)).containsExactly("informe a senha");
        assertThat(PoliticaSenha.violacoes("   ", null)).containsExactly("informe a senha");
    }
}
