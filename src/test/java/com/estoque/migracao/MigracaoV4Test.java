package com.estoque.migracao;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.math.BigDecimal;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Banco H2 próprio (fora do contexto Spring): sobe até a V3, grava dados com quantidades
 * inteiras como em produção, aplica a V4 e confere que nada se perdeu.
 * Para rodar contra um PostgreSQL vazio: {@code mvn test -Dtest=MigracaoV4Test
 * -Dmigracao.url=jdbc:postgresql://localhost:5432/teste -Dmigracao.usuario=... -Dmigracao.senha=...}
 */
class MigracaoV4Test {

    @Test
    void v4ConverteQuantidadesInteirasSemPerdaEMarcaProdutosComoUN() {
        DriverManagerDataSource ds = new DriverManagerDataSource(
                System.getProperty("migracao.url", "jdbc:h2:mem:migracao-v4;MODE=PostgreSQL;DB_CLOSE_DELAY=-1"),
                System.getProperty("migracao.usuario", "sa"), System.getProperty("migracao.senha", ""));
        JdbcTemplate jdbc = new JdbcTemplate(ds);

        migrarAte(ds, "3");
        jdbc.update("INSERT INTO produtos (id, sku, nome, preco_custo, preco_venda, quantidade_estoque, estoque_minimo) "
                + "VALUES (1, 'P-1', 'Filtro', 10.00, 20.00, 2147483647, 5)");
        jdbc.update("INSERT INTO ordens_servico (id, cliente, status, data_abertura) "
                + "VALUES (1, 'Maria', 'FINALIZADA', CURRENT_TIMESTAMP)");
        jdbc.update("INSERT INTO itens_ordem_servico (ordem_servico_id, produto_id, quantidade, preco_unitario, subtotal) "
                + "VALUES (1, 1, 3, 20.00, 60.00)");
        jdbc.update("INSERT INTO movimentacoes_estoque (produto_id, tipo, origem, quantidade, preco_unitario, valor_total, "
                + "saldo_apos, ordem_servico_id, data_movimentacao) "
                + "VALUES (1, 'SAIDA', 'ORDEM_SERVICO', 3, 20.00, 60.00, 2147483647, 1, CURRENT_TIMESTAMP)");

        migrarAte(ds, "4");

        Map<String, Object> produto = jdbc.queryForMap(
                "SELECT quantidade_estoque, estoque_minimo, unidade FROM produtos WHERE id = 1");
        assertThat((BigDecimal) produto.get("quantidade_estoque")).isEqualByComparingTo("2147483647");
        assertThat((BigDecimal) produto.get("estoque_minimo")).isEqualByComparingTo("5");
        assertThat(produto.get("unidade")).isEqualTo("UN");
        assertThat(jdbc.queryForObject("SELECT quantidade FROM itens_ordem_servico", BigDecimal.class))
                .isEqualByComparingTo("3");
        Map<String, Object> mov = jdbc.queryForMap("SELECT quantidade, saldo_apos FROM movimentacoes_estoque");
        assertThat((BigDecimal) mov.get("quantidade")).isEqualByComparingTo("3");
        assertThat((BigDecimal) mov.get("saldo_apos")).isEqualByComparingTo("2147483647");

        // depois da V4: aceita 3 casas e mantém as travas de V1
        jdbc.update("UPDATE produtos SET quantidade_estoque = 1.250 WHERE id = 1");
        assertThat(jdbc.queryForObject("SELECT quantidade_estoque FROM produtos", BigDecimal.class))
                .hasToString("1.250");
        assertThatThrownBy(() -> jdbc.update("UPDATE produtos SET quantidade_estoque = -0.001 WHERE id = 1"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE produtos SET unidade = 'TON' WHERE id = 1"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .satisfies(e -> assertThat(e.getMessage()).containsIgnoringCase("ck_produtos_unidade"));
    }

    private static void migrarAte(DriverManagerDataSource ds, String versao) {
        Flyway.configure().dataSource(ds).locations("classpath:db/migration").target(versao).load().migrate();
    }
}
