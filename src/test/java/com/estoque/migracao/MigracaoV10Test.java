package com.estoque.migracao;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * V10 (auditoria #39): o contado do fechamento pode ser negativo fora do dinheiro (extrato com estorno),
 * e o dinheiro continua sem negativo. Banco H2 próprio; para PostgreSQL, como no MigracaoV4Test:
 * {@code -Dmigracao.url=jdbc:postgresql://... -Dmigracao.usuario=... -Dmigracao.senha=...}
 */
class MigracaoV10Test {

    @Test
    void v10LiberaContadoNegativoSoForaDoDinheiroEPreservaAsConferencias() {
        DriverManagerDataSource ds = new DriverManagerDataSource(
                System.getProperty("migracao.url", "jdbc:h2:mem:migracao-v10;MODE=PostgreSQL;DB_CLOSE_DELAY=-1"),
                System.getProperty("migracao.usuario", "sa"), System.getProperty("migracao.senha", ""));
        JdbcTemplate jdbc = new JdbcTemplate(ds);

        migrarAte(ds, "9");
        jdbc.update("INSERT INTO usuarios (id, login, nome, senha_hash, perfil, ativo, data_criacao) "
                + "VALUES (900, 'op-v10', 'Operador', 'x', 'CAIXA', TRUE, CURRENT_TIMESTAMP)");
        jdbc.update("INSERT INTO caixas (id, operador_id, status, fundo_troco, data_abertura, data_fechamento, "
                + "total_esperado, total_contado, diferenca, fechado_por) "
                + "VALUES (900, 900, 'FECHADO', 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 10, 10, 0, 'op-v10')");
        jdbc.update("INSERT INTO conferencias_caixa (caixa_id, forma_pagamento, valor_esperado, valor_contado, diferenca) "
                + "VALUES (900, 'DINHEIRO', 10, 10, 0)");
        assertThatThrownBy(() -> inserirConferencia(jdbc, "PIX", "-50"))
                .as("antes da V10 o banco recusava qualquer contado negativo")
                .isInstanceOf(DataIntegrityViolationException.class);

        migrarAte(ds, "10");

        assertThat(jdbc.queryForObject("SELECT valor_contado FROM conferencias_caixa WHERE forma_pagamento = 'DINHEIRO'",
                BigDecimal.class)).isEqualByComparingTo("10");
        inserirConferencia(jdbc, "PIX", "-50");
        assertThat(jdbc.queryForObject("SELECT valor_contado FROM conferencias_caixa WHERE forma_pagamento = 'PIX'",
                BigDecimal.class)).isEqualByComparingTo("-50");
        assertThatThrownBy(() -> jdbc.update(
                "UPDATE conferencias_caixa SET valor_contado = -1 WHERE forma_pagamento = 'DINHEIRO'"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private static void inserirConferencia(JdbcTemplate jdbc, String forma, String contado) {
        jdbc.update("INSERT INTO conferencias_caixa (caixa_id, forma_pagamento, valor_esperado, valor_contado, diferenca) "
                + "VALUES (900, ?, ?, ?, 0)", forma, new BigDecimal(contado), new BigDecimal(contado));
    }

    private static void migrarAte(DriverManagerDataSource ds, String versao) {
        Flyway.configure().dataSource(ds).locations("classpath:db/migration").target(versao).load().migrate();
    }
}
