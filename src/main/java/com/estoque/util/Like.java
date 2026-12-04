package com.estoque.util;

/**
 * Texto digitado pelo usuário usado dentro de um LIKE: {@code %} e {@code _} viram texto, não curinga
 * (AUDITORIA #22). A consulta precisa declarar {@code escape '!'}, por exemplo
 * {@code lower(x) like lower(concat('%', :q, '%')) escape '!'}.
 */
public final class Like {

    private Like() {
    }

    public static String literal(String texto) {
        return texto.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }
}
