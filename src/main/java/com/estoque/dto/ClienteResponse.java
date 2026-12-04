package com.estoque.dto;

import com.estoque.model.Cliente;
import com.estoque.model.Documento;

import java.time.LocalDateTime;

/**
 * documento sem pontuação (a tela formata). Inteiro só para o ADMIN; para os demais perfis vem mascarado
 * ({@link Documento#mascarar}), LGPD (auditoria #41).
 */
public record ClienteResponse(
        Long id,
        String nome,
        String documento,
        String telefone,
        String email,
        boolean ativo,
        LocalDateTime dataCadastro) {

    public static ClienteResponse from(Cliente c, boolean documentoInteiro) {
        String documento = documentoInteiro ? c.getDocumento() : Documento.mascarar(c.getDocumento());
        return new ClienteResponse(c.getId(), c.getNome(), documento, c.getTelefone(), c.getEmail(),
                c.isAtivo(), c.getDataCadastro());
    }
}
