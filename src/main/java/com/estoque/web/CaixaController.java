package com.estoque.web;

import com.estoque.dto.AbrirCaixaRequest;
import com.estoque.dto.CaixaResponse;
import com.estoque.dto.CaixaResumo;
import com.estoque.dto.FecharCaixaRequest;
import com.estoque.dto.MovimentoCaixaRequest;
import com.estoque.model.StatusCaixa;
import com.estoque.service.CaixaService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springdoc.core.annotations.ParameterObject;
import com.estoque.util.Paginacao;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

@RestController
@RequestMapping("/api/caixas")
@Tag(name = "Caixa (PDV)")
public class CaixaController {

    private final CaixaService service;

    public CaixaController(CaixaService service) {
        this.service = service;
    }

    /** Abre o caixa de quem está logado. 409 se ele já tiver um aberto. */
    @PostMapping("/abrir")
    public ResponseEntity<CaixaResponse> abrir(@Valid @RequestBody AbrirCaixaRequest req) {
        CaixaResponse aberto = service.abrir(req);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/caixas/{id}").buildAndExpand(aberto.id()).toUri();
        return ResponseEntity.created(location).body(aberto);
    }

    @PostMapping("/{id}/sangria")
    public CaixaResponse sangria(@PathVariable Long id, @Valid @RequestBody MovimentoCaixaRequest req) {
        return service.sangria(id, req);
    }

    @PostMapping("/{id}/suprimento")
    public CaixaResponse suprimento(@PathVariable Long id, @Valid @RequestBody MovimentoCaixaRequest req) {
        return service.suprimento(id, req);
    }

    /** Confere o contado com o esperado por forma de pagamento e registra a diferença. */
    @PostMapping("/{id}/fechar")
    public CaixaResponse fechar(@PathVariable Long id, @Valid @RequestBody FecharCaixaRequest req) {
        return service.fechar(id, req);
    }

    @GetMapping("/atual")
    public CaixaResponse atual() {
        return service.atual();
    }

    @GetMapping("/{id}")
    public CaixaResponse buscar(@PathVariable Long id) {
        return service.buscar(id);
    }

    /**
     * O perfil CAIXA recebe só os próprios caixas; o filtro {@code operador} vale para ADMIN e VENDAS.
     * Mais recentes primeiro; o sort enviado é ignorado.
     */
    @GetMapping
    public Page<CaixaResumo> listar(@RequestParam(required = false) StatusCaixa status,
                                    @RequestParam(required = false) String operador,
                                    @ParameterObject @PageableDefault(size = 20) Pageable pageable) {
        return service.listar(status, operador, Paginacao.semOrdenacao(pageable));
    }
}
