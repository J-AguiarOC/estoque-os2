package com.estoque.migracao;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Banco H2 próprio: sobe até a V7 com um produto, aplica a V8 e confere que o produto continua
 * igual (sem código) e que o banco recusa código fora do formato ou repetido.
 * Contra um PostgreSQL vazio: {@code mvn test -Dtest=MigracaoV8Test -Dmigracao.url=jdbc:postgresql://...
 * -Dmigracao.usuario=... -Dmigracao.senha=...}
 */
class MigracaoV8Test {

    @Test
    void v8AcrescentaCodigoDeBarrasOpcionalUnicoESoComDigitos() {
        DriverManagerDataSource ds = new DriverManagerDataSource(
                System.getProperty("migracao.url", "jdbc:h2:mem:migracao-v8;MODE=PostgreSQL;DB_CLOSE_DELAY=-1"),
                System.getProperty("migracao.usuario", "sa"), System.getProperty("migracao.senha", ""));
        JdbcTemplate jdbc = new JdbcTemplate(ds);

        migrarAte(ds, "7");
        jdbc.update("INSERT INTO produtos (id, sku, nome, preco_custo, preco_venda, quantidade_estoque, estoque_minimo, unidade) "
                + "VALUES (1, 'P-1', 'Filtro', 10.00, 20.00, 5.000, 1.000, 'UN')");

        migrarAte(ds, "8");

        Map<String, Object> produto = jdbc.queryForMap("SELECT sku, nome, codigo_barras FROM produtos WHERE id = 1");
        assertThat(produto.get("sku")).isEqualTo("P-1");
        assertThat(produto.get("nome")).isEqualTo("Filtro");
        assertThat(produto.get("codigo_barras")).isNull();

        jdbc.update("UPDATE produtos SET codigo_barras = '07891234567895' WHERE id = 1");
        assertThat(jdbc.queryForObject("SELECT codigo_barras FROM produtos WHERE id = 1", String.class))
                .isEqualTo("07891234567895");

        for (String invalido : new String[] {"1234567", "123456789012A", "7891 234"}) {
            assertThatThrownBy(() -> jdbc.update("UPDATE produtos SET codigo_barras = ? WHERE id = 1", invalido))
                    .isInstanceOf(DataIntegrityViolationException.class);
        }

        // vários produtos sem código convivem; o mesmo código em dois, não
        jdbc.update("INSERT INTO produtos (id, sku, nome, preco_custo, preco_venda, quantidade_estoque, estoque_minimo, unidade) "
                + "VALUES (2, 'P-2', 'Vela', 1.00, 2.00, 0, 0, 'UN'), (3, 'P-3', 'Óleo', 1.00, 2.00, 0, 0, 'L')");
        assertThatThrownBy(() -> jdbc.update("UPDATE produtos SET codigo_barras = '07891234567895' WHERE id = 2"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private static void migrarAte(DriverManagerDataSource ds, String versao) {
        Flyway.configure().dataSource(ds).locations("classpath:db/migration").target(versao).load().migrate();
    }
}
