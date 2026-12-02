package com.estoque.web;

import com.estoque.dto.ClienteRequest;
import com.estoque.dto.ClienteResponse;
import com.estoque.service.ClienteService;
import com.estoque.util.Paginacao;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.Set;

/**
 * Cadastro de clientes (escopo 4.2). Buscar e cadastrar: ADMIN, VENDAS e CAIXA; alterar: ADMIN e VENDAS;
 * inativar e reativar: ADMIN (regras no SecurityConfig).
 */
@RestController
@RequestMapping("/api/clientes")
@Tag(name = "Clientes")
public class ClienteController {

    static final Set<String> ORDENACAO = Set.of("nome", "dataCadastro");

    private final ClienteService service;

    public ClienteController(ClienteService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<ClienteResponse> criar(@Valid @RequestBody ClienteRequest req) {
        ClienteResponse criado = service.criar(req);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(criado.id()).toUri();
        return ResponseEntity.created(location).body(criado);
    }

    /** Parte do nome ou começo do CPF/CNPJ; só ativos, a menos que {@code inativos=true}. */
    @GetMapping
    public Page<ClienteResponse> listar(@RequestParam(defaultValue = "") String q,
                                        @RequestParam(defaultValue = "false") boolean inativos,
                                        @ParameterObject @PageableDefault(size = 20, sort = "nome") Pageable pageable) {
        return service.listar(q, inativos, Paginacao.ordenacaoPermitida(pageable, ORDENACAO));
    }

    @GetMapping("/{id}")
    public ClienteResponse buscar(@PathVariable Long id) {
        return service.buscar(id);
    }

    @PutMapping("/{id}")
    public ClienteResponse atualizar(@PathVariable Long id, @Valid @RequestBody ClienteRequest req) {
        return service.atualizar(id, req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void inativar(@PathVariable Long id) {
        service.inativar(id);
    }

    @PostMapping("/{id}/reativar")
    public ClienteResponse reativar(@PathVariable Long id) {
        return service.reativar(id);
    }
}
