package com.estoque.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Só o nome é obrigatório. documento: CPF ou CNPJ, com ou sem pontuação (os verificadores são conferidos).
 * Campos vazios ficam sem valor.
 */
public record ClienteRequest(
        @NotBlank @Size(max = 120) String nome,
        @Size(max = 20) String documento,
        @Size(max = 20) @Pattern(regexp = "[0-9()+\\- ]*", message = "use só números, espaço, parênteses, + e -")
        String telefone,
        @Size(max = 120) @Email String email) {
}
