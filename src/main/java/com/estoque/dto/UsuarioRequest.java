package com.estoque.dto;

import com.estoque.model.Perfil;
import com.estoque.security.SenhaForte;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UsuarioRequest(
        @NotBlank @Size(min = 3, max = 50) @Pattern(regexp = "[A-Za-z0-9._-]+") String login,
        @NotBlank @Size(max = 120) String nome,
        @SenhaForte String senha,
        @NotNull Perfil perfil) {
}
