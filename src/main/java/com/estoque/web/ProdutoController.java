package com.estoque.web;

import com.estoque.dto.ImportacaoProdutosResponse;
import com.estoque.dto.MovimentacaoRequest;
import com.estoque.dto.MovimentacaoResponse;
import com.estoque.dto.ProdutoRequest;
import com.estoque.dto.ProdutoResponse;
import com.estoque.exception.BusinessException;
import com.estoque.service.EstoqueService;
import com.estoque.service.ImportacaoProdutoService;
import com.estoque.service.ProdutoService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springdoc.core.annotations.ParameterObject;
import com.estoque.util.Paginacao;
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

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.util.Set;

@RestController
@RequestMapping("/api/produtos")
@Tag(name = "Produtos e movimentações de estoque")
public class ProdutoController {

    private final ProdutoService produtos;
    private final EstoqueService estoque;
    private final ImportacaoProdutoService importacao;

    public ProdutoController(ProdutoService produtos, EstoqueService estoque, ImportacaoProdutoService importacao) {
        this.produtos = produtos;
        this.estoque = estoque;
        this.importacao = importacao;
    }

    @PostMapping
    public ResponseEntity<ProdutoResponse> criar(@Valid @RequestBody ProdutoRequest req) {
        ProdutoResponse criado = produtos.criar(req);
        return ResponseEntity.created(location(criado.id())).body(criado);
    }

    /** Ordenação só por estes campos; precoCusto fica de fora (revelaria a ordem dos custos a VENDAS e CAIXA). */
    static final Set<String> ORDENACAO = Set.of("nome", "sku", "precoVenda", "quantidadeEstoque", "estoqueMinimo");

    /** Só ativos, a menos que {@code inativos=true} (tela de produtos, para reativar). */
    @GetMapping
    public Page<ProdutoResponse> listar(@RequestParam(defaultValue = "") String q,
                                        @RequestParam(defaultValue = "false") boolean inativos,
                                        @ParameterObject @PageableDefault(size = 20, sort = "nome") Pageable pageable) {
        return produtos.listar(q, inativos, Paginacao.ordenacaoPermitida(pageable, ORDENACAO));
    }

    /** Leitor de código de barras da tela de venda (todos os perfis logados). */
    @GetMapping("/codigo/{codigo}")
    public ProdutoResponse buscarPorCodigoBarras(@PathVariable String codigo) {
        return produtos.buscarPorCodigoBarras(codigo);
    }

    /**
     * Carga de produtos novos por planilha CSV (corpo = o arquivo, até 2 MB). {@code simular=true} só confere e
     * não grava. Sem simulação é tudo ou nada: com erro em qualquer linha, nada entra (resposta 200 com os erros).
     */
    @PostMapping(path = "/importacao", consumes = {"text/csv", "text/plain", "application/octet-stream"})
    public ImportacaoProdutosResponse importar(@RequestParam(defaultValue = "true") boolean simular,
                                               HttpServletRequest request) throws IOException {
        byte[] arquivo;
        try (InputStream in = request.getInputStream()) {
            arquivo = in.readNBytes(TAMANHO_MAXIMO_IMPORTACAO + 1);
        }
        if (arquivo.length > TAMANHO_MAXIMO_IMPORTACAO) {
            throw new BusinessException("O arquivo passa de 2 MB. Divida a planilha em partes.");
        }
        return importacao.importar(arquivo, simular);
    }

    static final int TAMANHO_MAXIMO_IMPORTACAO = 2 * 1024 * 1024;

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

    @PostMapping("/{id}/reativar")
    public ProdutoResponse reativar(@PathVariable Long id) {
        return produtos.reativar(id);
    }

    @PostMapping("/{id}/movimentacoes")
    @ResponseStatus(HttpStatus.CREATED)
    public MovimentacaoResponse movimentar(@PathVariable Long id, @Valid @RequestBody MovimentacaoRequest req) {
        return estoque.registrar(id, req);
    }

    /** Mais recentes primeiro; o sort enviado é ignorado. */
    @GetMapping("/{id}/movimentacoes")
    public Page<MovimentacaoResponse> historico(@PathVariable Long id,
                                                @ParameterObject @PageableDefault(size = 20) Pageable pageable) {
        return estoque.historico(id, Paginacao.semOrdenacao(pageable));
    }

    private static URI location(Long id) {
        return ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(id).toUri();
    }
}
