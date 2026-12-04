package com.estoque.web;

import com.estoque.dto.AuditoriaResponse;
import com.estoque.model.AcaoAuditada;
import com.estoque.service.AuditoriaService;
import com.estoque.util.Paginacao;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/** Somente ADMIN (regra definida em SecurityConfig). Mais recentes primeiro; a ordenação é fixa. */
@RestController
@RequestMapping("/api/auditoria")
@Tag(name = "Auditoria (somente ADMIN)")
public class AuditoriaController {

    private final AuditoriaService auditoria;

    public AuditoriaController(AuditoriaService auditoria) {
        this.auditoria = auditoria;
    }

    /**
     * Filtros opcionais: ação, login de quem fez, período ({@code de} e {@code ate} inclusive, formato
     * 2026-12-31) e o registro afetado ({@code entidade}, ex.: ORDEM_SERVICO, e {@code entidadeId}).
     */
    @GetMapping
    public Page<AuditoriaResponse> buscar(
            @RequestParam(required = false) AcaoAuditada acao,
            @RequestParam(required = false) String usuario,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @RequestParam(required = false) String entidade,
            @RequestParam(required = false) Long entidadeId,
            @ParameterObject @PageableDefault(size = 50) Pageable pageable) {
        return auditoria.buscar(new AuditoriaService.Filtro(acao, usuario, de, ate, entidade, entidadeId),
                Paginacao.semOrdenacao(pageable));
    }
}
