package com.estoque.exception;

/**
 * Validação que depende de mais de um campo ou do banco, feita no serviço.
 * Sai como 400 no mesmo formato da Bean Validation: {@code erros.<campo>}.
 */
public class CampoInvalidoException extends RuntimeException {

    private final String campo;

    public CampoInvalidoException(String campo, String mensagem) {
        super(mensagem);
        this.campo = campo;
    }

    public String getCampo() {
        return campo;
    }
}
