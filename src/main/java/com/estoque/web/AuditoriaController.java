package com.estoque.web;

import com.estoque.dto.AuditoriaResponse;
import com.estoque.service.AuditoriaService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springdoc.core.annotations.ParameterObject;
import com.estoque.util.Paginacao;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Somente ADMIN (regra definida em SecurityConfig). Mais recentes primeiro; a ordenação é fixa. */
@RestController
@RequestMapping("/api/auditoria")
@Tag(name = "Auditoria (somente ADMIN)")
public class AuditoriaController {

    private final AuditoriaService auditoria;

    public AuditoriaController(AuditoriaService auditoria) {
        this.auditoria = auditoria;
    }

    @GetMapping
    public Page<AuditoriaResponse> buscar(@RequestParam(required = false) String entidade,
                                          @RequestParam(required = false) Long entidadeId,
                                          @ParameterObject @PageableDefault(size = 50) Pageable pageable) {
        return auditoria.buscar(entidade, entidadeId, Paginacao.semOrdenacao(pageable));
    }
}
