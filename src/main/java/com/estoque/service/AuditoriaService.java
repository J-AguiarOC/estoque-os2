package com.estoque.service;

import com.estoque.dto.AuditoriaResponse;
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

    @Transactional(readOnly = true)
    public Page<AuditoriaResponse> buscar(String entidade, Long entidadeId, Pageable pageable) {
        return auditoria.buscar(entidade, entidadeId, pageable).map(AuditoriaResponse::from);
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
