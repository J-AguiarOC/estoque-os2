package com.estoque.model;

import com.estoque.exception.CampoInvalidoException;

/**
 * CPF ou CNPJ do cliente. Guardado sem pontuação e em maiúsculas; os dígitos verificadores são conferidos.
 * <ul>
 *   <li>CPF: 11 dígitos;</li>
 *   <li>CNPJ: 14 caracteres. Desde julho de 2026 a Receita emite CNPJ alfanumérico: as 12 primeiras
 *       posições podem ter letras (A-Z), os 2 verificadores continuam numéricos. No cálculo, cada caractere
 *       vale o seu código ASCII menos 48 (dígitos valem o próprio número; A = 17, B = 18...).</li>
 * </ul>
 * Sequências repetidas (000.000.000-00, 11.111.111/1111-11) passam na conta, mas são recusadas.
 */
public final class Documento {

    private static final String CAMPO = "documento";

    private Documento() {
    }

    /** Vazio vira null (cliente sem documento). Inválido: 400 em {@code erros.documento}. */
    public static String normalizar(String documento) {
        if (documento == null || documento.isBlank()) {
            return null;
        }
        String d = semPontuacao(documento);
        if (d.matches("\\d{11}")) {
            if (!cpfValido(d)) {
                throw new CampoInvalidoException(CAMPO, "CPF inválido: confira os números");
            }
            return d;
        }
        if (d.matches("[0-9A-Z]{12}\\d{2}")) {
            if (!cnpjValido(d)) {
                throw new CampoInvalidoException(CAMPO, "CNPJ inválido: confira os caracteres");
            }
            return d;
        }
        throw new CampoInvalidoException(CAMPO, "Informe um CPF (11 dígitos) ou um CNPJ (14 caracteres)");
    }

    /**
     * Documento para quem não pode vê-lo inteiro (LGPD, auditoria #41), sem pontuação como o original:
     * CPF mostra só os 6 dígitos do meio ({@code ***982247**}), CNPJ só a raiz sem o primeiro par
     * ({@code **222333******}). A tela formata igual ao documento inteiro.
     */
    public static String mascarar(String documento) {
        if (documento == null) {
            return null;
        }
        if (documento.length() == 11) {
            return "***" + documento.substring(3, 9) + "**";
        }
        if (documento.length() == 14) {
            return "**" + documento.substring(2, 8) + "******";
        }
        return "*".repeat(documento.length());
    }

    /** O texto é uma máscara devolvida pela API (o formulário reenvia o que recebeu). */
    public static boolean mascarado(String texto) {
        return texto != null && texto.indexOf('*') >= 0;
    }

    /**
     * Tira pontos, traços, barras e espaços; só a-z vira A-Z. Serve também para a busca. Não usa
     * {@code toUpperCase}: ele transforma ı em I e ſ em S, que passariam como letra de CNPJ (AUDITORIA #58).
     */
    public static String semPontuacao(String texto) {
        String limpo = texto.replaceAll("[\\s./-]", "");
        StringBuilder sb = new StringBuilder(limpo.length());
        for (int i = 0; i < limpo.length(); i++) {
            char c = limpo.charAt(i);
            sb.append(c >= 'a' && c <= 'z' ? (char) (c - 'a' + 'A') : c);
        }
        return sb.toString();
    }

    static boolean cpfValido(String cpf) {
        if (repetido(cpf)) {
            return false;
        }
        return verificador(cpf, 9, 10) == valor(cpf.charAt(9)) && verificador(cpf, 10, 11) == valor(cpf.charAt(10));
    }

    /** Pesos de 2 a 9, recomeçando, da direita para a esquerda. */
    static boolean cnpjValido(String cnpj) {
        if (repetido(cnpj)) {
            return false;
        }
        return verificadorCnpj(cnpj, 12) == valor(cnpj.charAt(12))
                && verificadorCnpj(cnpj, 13) == valor(cnpj.charAt(13));
    }

    /** CPF: pesos decrescentes a partir de {@code pesoInicial} sobre as {@code tamanho} primeiras posições. */
    private static int verificador(String s, int tamanho, int pesoInicial) {
        int soma = 0;
        for (int i = 0; i < tamanho; i++) {
            soma += valor(s.charAt(i)) * (pesoInicial - i);
        }
        int resto = (soma * 10) % 11;
        return resto == 10 ? 0 : resto;
    }

    private static int verificadorCnpj(String s, int tamanho) {
        int soma = 0;
        int peso = 2;
        for (int i = tamanho - 1; i >= 0; i--) {
            soma += valor(s.charAt(i)) * peso;
            peso = peso == 9 ? 2 : peso + 1;
        }
        int resto = soma % 11;
        return resto < 2 ? 0 : 11 - resto;
    }

    private static int valor(char c) {
        return c - '0';
    }

    private static boolean repetido(String s) {
        return s.chars().allMatch(c -> c == s.charAt(0));
    }
}
