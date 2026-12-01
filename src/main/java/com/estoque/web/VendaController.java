package com.estoque.web;

import com.estoque.dto.VendaRequest;
import com.estoque.dto.VendaResponse;
import com.estoque.service.VendaService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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

@RestController
@RequestMapping("/api/vendas")
@Tag(name = "Vendas (PDV)")
public class VendaController {

    /** Cabeçalho de quem reenvia: indica que a resposta é de uma venda já gravada. */
    public static final String REENVIO = "Idempotent-Replayed";

    private final VendaService service;

    public VendaController(VendaService service) {
        this.service = service;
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

    @GetMapping("/{id}")
    public VendaResponse buscar(@PathVariable Long id) {
        return service.buscar(id);
    }
}
