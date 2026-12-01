package com.estoque.web;

import com.estoque.dto.MovimentacaoRequest;
import com.estoque.dto.MovimentacaoResponse;
import com.estoque.dto.ProdutoRequest;
import com.estoque.dto.ProdutoResponse;
import com.estoque.service.EstoqueService;
import com.estoque.service.ProdutoService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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

@RestController
@RequestMapping("/api/produtos")
@Tag(name = "Produtos e movimentações de estoque")
public class ProdutoController {

    private final ProdutoService produtos;
    private final EstoqueService estoque;

    public ProdutoController(ProdutoService produtos, EstoqueService estoque) {
        this.produtos = produtos;
        this.estoque = estoque;
    }

    @PostMapping
    public ResponseEntity<ProdutoResponse> criar(@Valid @RequestBody ProdutoRequest req) {
        ProdutoResponse criado = produtos.criar(req);
        return ResponseEntity.created(location(criado.id())).body(criado);
    }

    @GetMapping
    public Page<ProdutoResponse> listar(@RequestParam(defaultValue = "") String q,
                                        @PageableDefault(size = 20, sort = "nome") Pageable pageable) {
        return produtos.listar(q, pageable);
    }

    /** Leitor de código de barras da tela de venda (todos os perfis logados). */
    @GetMapping("/codigo/{codigo}")
    public ProdutoResponse buscarPorCodigoBarras(@PathVariable String codigo) {
        return produtos.buscarPorCodigoBarras(codigo);
    }

    @GetMapping("/{id}")
    public ProdutoResponse buscar(@PathVariable Long id) {
        return produtos.buscar(id);
    }

    @PutMapping("/{id}")
    public ProdutoResponse atualizar(@PathVariable Long id, @Valid @RequestBody ProdutoRequest req) {
        return produtos.atualizar(id, req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void inativar(@PathVariable Long id) {
        produtos.inativar(id);
    }

    @PostMapping("/{id}/movimentacoes")
    @ResponseStatus(HttpStatus.CREATED)
    public MovimentacaoResponse movimentar(@PathVariable Long id, @Valid @RequestBody MovimentacaoRequest req) {
        return estoque.registrar(id, req);
    }

    @GetMapping("/{id}/movimentacoes")
    public Page<MovimentacaoResponse> historico(@PathVariable Long id, @PageableDefault(size = 20) Pageable pageable) {
        return estoque.historico(id, pageable);
    }

    private static URI location(Long id) {
        return ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(id).toUri();
    }
}
