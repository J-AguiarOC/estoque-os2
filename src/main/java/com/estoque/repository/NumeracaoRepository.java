package com.estoque.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Números sequenciais SEM lacunas (tabela {@code sequencias}). O UPDATE trava a linha até o fim da
 * transação: se ela for desfeita, o número volta junto. Chame por último, depois das validações,
 * para segurar a trava o mínimo possível.
 */
@Repository
public class NumeracaoRepository {

    public static final String VENDA = "VENDA";

    private final JdbcTemplate jdbc;

    public NumeracaoRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public long proximo(String nome) {
        if (jdbc.update("UPDATE sequencias SET ultimo_valor = ultimo_valor + 1 WHERE nome = ?", nome) != 1) {
            throw new IllegalStateException("Sequência inexistente: " + nome);
        }
        return jdbc.queryForObject("SELECT ultimo_valor FROM sequencias WHERE nome = ?", Long.class, nome);
    }
}
