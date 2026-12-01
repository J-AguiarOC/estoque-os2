package com.estoque.security;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Regras de senha forte para usuários criados ou redefinidos pela API.
 * Java puro: testável sem Spring. O bootstrap do admin não passa por aqui (ver AdminBootstrap).
 */
public final class PoliticaSenha {

    public static final int MIN_CARACTERES = 10;
    /** Limite do BCrypt: acima disso o Spring Security lança exceção (acentos ocupam 2 bytes). */
    public static final int MAX_BYTES = 72;

    /** Senhas que cumprem as regras de formato, mas são as primeiras de qualquer lista de ataque. */
    private static final Set<String> COMUNS = Set.of(
            "senha@1234", "senha12345", "senha123456", "senha@12345", "mudar@1234", "mudar12345",
            "admin12345", "admin@1234", "admin@12345", "administrador1", "password123", "password1234",
            "qwerty12345", "abc1234567", "abcd123456", "a123456789", "estoque123", "estoque2026",
            "vendas12345", "trocar12345");

    private PoliticaSenha() {
    }

    /** Lista de violações (vazia = senha aceita). O login é opcional. */
    public static List<String> violacoes(String senha, String login) {
        List<String> erros = new ArrayList<>();
        if (senha == null || senha.isBlank()) {
            erros.add("informe a senha");
            return erros;
        }
        if (senha.codePointCount(0, senha.length()) < MIN_CARACTERES) {
            erros.add("mínimo de %d caracteres".formatted(MIN_CARACTERES));
        }
        if (senha.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            erros.add("máximo de %d bytes (letras acentuadas contam 2)".formatted(MAX_BYTES));
        }
        if (senha.chars().noneMatch(Character::isLowerCase)) {
            erros.add("pelo menos uma letra minúscula");
        }
        if (senha.chars().noneMatch(Character::isUpperCase)) {
            erros.add("pelo menos uma letra maiúscula");
        }
        if (senha.chars().noneMatch(Character::isDigit)) {
            erros.add("pelo menos um número");
        }
        String minuscula = senha.toLowerCase(Locale.ROOT);
        if (COMUNS.contains(minuscula)) {
            erros.add("senha muito comum");
        }
        if (login != null && !login.isBlank() && minuscula.contains(login.trim().toLowerCase(Locale.ROOT))) {
            erros.add("não pode conter o login");
        }
        return erros;
    }

    public static String mensagem(List<String> violacoes) {
        return "Senha fraca: " + String.join("; ", violacoes);
    }
}
