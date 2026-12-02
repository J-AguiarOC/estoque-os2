package com.estoque.util;

import com.estoque.exception.CampoInvalidoException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.Set;
import java.util.TreeSet;

/**
 * O sort do cliente vira ORDER BY: um campo inexistente dava 500 e um campo sensível (custo)
 * revelaria a ordem dos valores a quem não pode vê-los. Por isso:
 * listas de ordem fixa descartam o sort; as que ordenam aceitam só uma lista fechada de campos.
 */
public final class Paginacao {

    private Paginacao() {
    }

    /** Mantém página e tamanho; a ordem é a da consulta (ex.: mais recentes primeiro). */
    public static Pageable semOrdenacao(Pageable pageable) {
        return pageable.isUnpaged() ? pageable : PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
    }

    /** 400 ({@code erros.sort}) se algum campo de ordenação não estiver na lista. */
    public static Pageable ordenacaoPermitida(Pageable pageable, Set<String> campos) {
        for (Sort.Order ordem : pageable.getSort()) {
            if (!campos.contains(ordem.getProperty())) {
                throw new CampoInvalidoException("sort", "Ordenação por '%s' não é aceita. Use: %s (ex.: nome,desc)"
                        .formatted(ordem.getProperty(), String.join(", ", new TreeSet<>(campos))));
            }
        }
        return pageable;
    }
}
