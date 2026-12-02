package com.estoque.service;

import com.estoque.dto.ClienteRequest;
import com.estoque.dto.ClienteResponse;
import com.estoque.exception.ConflictException;
import com.estoque.exception.NotFoundException;
import com.estoque.model.Cliente;
import com.estoque.model.Documento;
import com.estoque.repository.ClienteRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cadastro de clientes. Quem pode o quê fica no SecurityConfig (rota e método): buscar e cadastrar
 * ADMIN, VENDAS e CAIXA; alterar ADMIN e VENDAS; inativar e reativar só ADMIN; ESTOQUE nada.
 */
@Service
public class ClienteService {

    private final ClienteRepository clientes;

    public ClienteService(ClienteRepository clientes) {
        this.clientes = clientes;
    }

    @Transactional
    public ClienteResponse criar(ClienteRequest req) {
        String documento = Documento.normalizar(req.documento());
        if (documento != null && clientes.existsByDocumento(documento)) {
            throw documentoEmUso();
        }
        return ClienteResponse.from(clientes.save(new Cliente(req.nome(), documento, req.telefone(), req.email())));
    }

    @Transactional
    public ClienteResponse atualizar(Long id, ClienteRequest req) {
        Cliente c = obter(id);
        String documento = Documento.normalizar(req.documento());
        if (documento != null && clientes.existsByDocumentoAndIdNot(documento, id)) {
            throw documentoEmUso();
        }
        c.atualizar(req.nome(), documento, req.telefone(), req.email());
        return ClienteResponse.from(c);
    }

    @Transactional(readOnly = true)
    public ClienteResponse buscar(Long id) {
        return ClienteResponse.from(obter(id));
    }

    /** Parte do nome ou começo do CPF/CNPJ (com ou sem pontuação). */
    @Transactional(readOnly = true)
    public Page<ClienteResponse> listar(String q, boolean incluirInativos, Pageable pageable) {
        String texto = q == null ? "" : q.trim();
        return clientes.buscar(texto, Documento.semPontuacao(texto), incluirInativos, pageable)
                .map(ClienteResponse::from);
    }

    @Transactional
    public void inativar(Long id) {
        obter(id).inativar();
    }

    @Transactional
    public ClienteResponse reativar(Long id) {
        Cliente c = obter(id);
        c.reativar();
        return ClienteResponse.from(c);
    }

    private Cliente obter(Long id) {
        return clientes.findById(id)
                .orElseThrow(() -> new NotFoundException("Cliente %d não encontrado".formatted(id)));
    }

    private static ConflictException documentoEmUso() {
        return new ConflictException("Já existe um cliente com este CPF/CNPJ");
    }
}
