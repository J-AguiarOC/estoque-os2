package com.estoque.dto;

import com.estoque.model.Perfil;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Nome e perfil. O login não muda (é o que fica na auditoria); a senha tem rota própria. */
public record UsuarioAtualizacaoRequest(
        @NotBlank @Size(max = 120) String nome,
        @NotNull Perfil perfil) {
}
