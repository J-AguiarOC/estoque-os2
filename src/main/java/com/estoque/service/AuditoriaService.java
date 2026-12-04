package com.estoque.service;

import com.estoque.dto.AuditoriaResponse;
import com.estoque.exception.CampoInvalidoException;
import com.estoque.model.AcaoAuditada;
import com.estoque.model.Auditoria;
import com.estoque.repository.AuditoriaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Locale;

@Service
public class AuditoriaService {

    /** Login gravado quando não há usuário autenticado (tarefas internas). */
    public static final String SISTEMA = "sistema";

    private final AuditoriaRepository auditoria;

    public AuditoriaService(AuditoriaRepository auditoria) {
        this.auditoria = auditoria;
    }

    /**
     * Grava na MESMA transação da ação auditada (MANDATORY): se a ação for desfeita,
     * o registro também é. Assim não fica auditoria de algo que não aconteceu.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void registrar(AcaoAuditada acao, String entidade, Long entidadeId,
                          String campo, Object valorAnterior, Object valorNovo, String detalhe) {
        auditoria.save(new Auditoria(usuarioAtual(), acao, entidade, entidadeId, campo,
                texto(valorAnterior), texto(valorNovo), detalhe));
    }

    /** Filtros da consulta; todos opcionais. {@code de} e {@code ate} são dias inteiros; usuário é o login. */
    public record Filtro(AcaoAuditada acao, String usuario, LocalDate de, LocalDate ate,
                         String entidade, Long entidadeId) {
    }

    private static final LocalDateTime SEM_INICIO = LocalDateTime.of(1970, 1, 1, 0, 0);
    private static final LocalDateTime SEM_FIM = LocalDateTime.of(9999, 1, 1, 0, 0);

    @Transactional(readOnly = true)
    public Page<AuditoriaResponse> buscar(Filtro f, Pageable pageable) {
        if (f.de() != null && f.ate() != null && f.de().isAfter(f.ate())) {
            throw new CampoInvalidoException("de", "A data inicial deve ser anterior ou igual à final");
        }
        LocalDateTime inicio = f.de() == null ? SEM_INICIO : f.de().atStartOfDay();
        LocalDateTime fim = f.ate() == null ? SEM_FIM : f.ate().plusDays(1).atStartOfDay();
        String usuario = vazioParaNulo(f.usuario());
        String entidade = vazioParaNulo(f.entidade());
        return auditoria.buscar(inicio, fim, entidade == null ? null : entidade.toUpperCase(Locale.ROOT),
                        f.entidadeId(), f.acao(), usuario == null ? null : usuario.toLowerCase(Locale.ROOT), pageable)
                .map(AuditoriaResponse::from);
    }

    private static String vazioParaNulo(String texto) {
        return texto == null || texto.isBlank() ? null : texto.trim();
    }

    private static String usuarioAtual() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth == null || !auth.isAuthenticated() ? SISTEMA : auth.getName();
    }

    private static String texto(Object valor) {
        if (valor == null) {
            return null;
        }
        return valor instanceof BigDecimal bd ? bd.toPlainString() : valor.toString();
    }
}
