package com.estoque.web;

import com.estoque.dto.FinalizarOrdemRequest;
import com.estoque.dto.OrdemServicoRequest;
import com.estoque.dto.OrdemServicoResponse;
import com.estoque.dto.OrdemServicoResumo;
import com.estoque.model.StatusOrdemServico;
import com.estoque.service.ComprovanteOs;
import com.estoque.service.OrdemServicoService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springdoc.core.annotations.ParameterObject;
import com.estoque.util.Paginacao;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.time.LocalDate;
import java.util.Set;

@RestController
@RequestMapping("/api/ordens-servico")
@Tag(name = "Ordens de serviço")
public class OrdemServicoController {

    private final OrdemServicoService service;

    public OrdemServicoController(OrdemServicoService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<OrdemServicoResponse> criar(@Valid @RequestBody OrdemServicoRequest req) {
        OrdemServicoResponse criada = service.criar(req);
        return ResponseEntity.created(location(criada.id())).body(criada);
    }

    static final Set<String> ORDENACAO = Set.of("dataAbertura", "dataFechamento", "cliente", "status", "valorTotal");

    /**
     * Filtros opcionais: {@code q} (parte do nome do cliente ou o número exato da OS), situação, período de
     * abertura ({@code de} e {@code ate} inclusive, formato 2026-12-31) e cliente do cadastro.
     */
    @GetMapping
    public Page<OrdemServicoResumo> listar(
            @RequestParam(required = false) StatusOrdemServico status,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @RequestParam(required = false) Long clienteId,
            @ParameterObject @PageableDefault(size = 20, sort = "dataAbertura", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return service.listar(new OrdemServicoService.Filtro(status, q, de, ate, clienteId),
                Paginacao.ordenacaoPermitida(pageable, ORDENACAO));
    }

    @GetMapping("/{id}")
    public OrdemServicoResponse buscar(@PathVariable Long id) {
        return service.buscar(id);
    }

    /** Via da OS para o cliente (cupom de 80 mm, sem valor fiscal), impressa pelo navegador. */
    @GetMapping(value = "/{id}/comprovante", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> comprovante(@PathVariable Long id) {
        return Respostas.cupom(ComprovanteOs.html(service.buscar(id)));
    }

    /** Só enquanto a OS não estiver finalizada/cancelada. Os itens enviados substituem os atuais. */
    @PutMapping("/{id}")
    public OrdemServicoResponse atualizar(@PathVariable Long id, @Valid @RequestBody OrdemServicoRequest req) {
        return service.atualizar(id, req);
    }

    @PatchMapping("/{id}/iniciar")
    public OrdemServicoResponse iniciar(@PathVariable Long id) {
        return service.iniciar(id);
    }

    @PatchMapping("/{id}/aguardar-pecas")
    public OrdemServicoResponse aguardarPecas(@PathVariable Long id) {
        return service.aguardarPecas(id);
    }

    /** Baixa o estoque de todos os itens (tudo ou nada). Corpo opcional: {"solucao": "..."}. */
    @PatchMapping("/{id}/finalizar")
    public OrdemServicoResponse finalizar(@PathVariable Long id,
                                          @Valid @RequestBody(required = false) FinalizarOrdemRequest req) {
        return service.finalizar(id, req == null ? null : req.solucao());
    }

    @PatchMapping("/{id}/cancelar")
    public OrdemServicoResponse cancelar(@PathVariable Long id) {
        return service.cancelar(id);
    }

    private static URI location(Long id) {
        return ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(id).toUri();
    }
}
