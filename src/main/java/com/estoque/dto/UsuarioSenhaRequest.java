package com.estoque.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UsuarioSenhaRequest(@NotBlank @Size(min = 8, max = 100) String senha) {
}
