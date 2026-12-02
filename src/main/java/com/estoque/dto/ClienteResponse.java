package com.estoque.dto;

import com.estoque.model.Cliente;

import java.time.LocalDateTime;

/** documento sem pontuação (a tela formata). */
public record ClienteResponse(
        Long id,
        String nome,
        String documento,
        String telefone,
        String email,
        boolean ativo,
        LocalDateTime dataCadastro) {

    public static ClienteResponse from(Cliente c) {
        return new ClienteResponse(c.getId(), c.getNome(), c.getDocumento(), c.getTelefone(), c.getEmail(),
                c.isAtivo(), c.getDataCadastro());
    }
}
