package com.estoque.dto;

import jakarta.validation.constraints.NotNull;

public record UsuarioAtivoRequest(@NotNull Boolean ativo) {
}
