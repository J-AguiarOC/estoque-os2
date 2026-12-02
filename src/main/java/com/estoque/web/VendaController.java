package com.estoque.web;

import com.estoque.dto.CancelamentoVendaRequest;
import com.estoque.dto.DevolucaoVendaRequest;
import com.estoque.dto.VendaRequest;
import com.estoque.dto.VendaResponse;
import com.estoque.dto.VendaResumo;
import com.estoque.model.StatusVenda;
import com.estoque.util.Paginacao;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.RequestParam;
import java.time.LocalDate;
import com.estoque.service.Comprovante;
import com.estoque.service.DevolucaoService;
import com.estoque.service.VendaService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/vendas")
@Tag(name = "Vendas (PDV)")
public class VendaController {

    /** Cabeçalho de quem reenvia: indica que a resposta é de uma venda já gravada. */
    public static final String REENVIO = "Idempotent-Replayed";

    /** O comprovante só tem estilo embutido: nada de script, nada externo. */
    private static final String CSP_COMPROVANTE = "default-src 'none'; style-src 'unsafe-inline'";

    private final VendaService service;
    private final DevolucaoService devolucoes;

    public VendaController(VendaService service, DevolucaoService devolucoes) {
        this.service = service;
        this.devolucoes = devolucoes;
    }

    /**
     * Finaliza a venda (itens e pagamentos juntos, tudo ou nada) no caixa aberto de quem está logado.
     * O cabeçalho {@code Idempotency-Key} é obrigatório: gere uma chave por venda e reenvie a mesma em
     * caso de dúvida (duplo clique, queda de rede). O reenvio devolve 200 com a venda já gravada.
     */
    @PostMapping
    public ResponseEntity<VendaResponse> finalizar(@RequestHeader("Idempotency-Key") String chave,
                                                   @Valid @RequestBody VendaRequest req) {
        VendaService.Resultado r = service.finalizar(chave, req);
        if (!r.nova()) {
            return ResponseEntity.ok().header(REENVIO, "true").body(r.venda());
        }
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(r.venda().id()).toUri();
        return ResponseEntity.created(location).body(r.venda());
    }

    /**
     * Histórico de vendas, mais recentes primeiro (o sort enviado é ignorado). Período em dias inteiros
     * ({@code de} e {@code ate} inclusive, formato 2026-12-31). O perfil CAIXA recebe só as próprias vendas;
     * o filtro {@code operador} vale para ADMIN e VENDAS.
     */
    @GetMapping
    public Page<VendaResumo> listar(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @RequestParam(required = false) StatusVenda status,
            @RequestParam(required = false) Long numero,
            @RequestParam(required = false) Long caixaId,
            @RequestParam(required = false) String operador,
            @ParameterObject @PageableDefault(size = 20) Pageable pageable) {
        return service.listar(new VendaService.Filtro(de, ate, status, numero, caixaId, operador),
                Paginacao.semOrdenacao(pageable));
    }

    @GetMapping("/{id}")
    public VendaResponse buscar(@PathVariable Long id) {
        return service.buscar(id);
    }

    /** Cupom não fiscal de 80 mm em HTML, para o navegador imprimir. Mesma regra de acesso da consulta. */
    @GetMapping(value = "/{id}/comprovante", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> comprovante(@PathVariable Long id) {
        return ResponseEntity.ok()
                .contentType(new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8))
                .header("Content-Security-Policy", CSP_COMPROVANTE)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(Comprovante.html(service.buscar(id)));
    }

    /**
     * Cancelamento total (só ADMIN, motivo obrigatório): todos os itens ainda não devolvidos voltam ao
     * estoque e a venda passa a CANCELADA, sem ser apagada.
     */
    @PostMapping("/{id}/cancelar")
    public VendaResponse cancelar(@PathVariable Long id, @Valid @RequestBody CancelamentoVendaRequest req) {
        return devolucoes.cancelar(id, req);
    }

    /** Devolução parcial (só ADMIN, motivo obrigatório): os itens informados voltam ao estoque. */
    @PostMapping("/{id}/devolucoes")
    public VendaResponse devolver(@PathVariable Long id, @Valid @RequestBody DevolucaoVendaRequest req) {
        return devolucoes.devolver(id, req);
    }
}
