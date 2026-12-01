package com.estoque.dto;

import com.estoque.security.SenhaForte;

public record UsuarioSenhaRequest(@SenhaForte String senha) {
}
