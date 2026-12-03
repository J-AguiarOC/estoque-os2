package db.migration;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Auditoria #39: no fechamento, o contado pode ser negativo fora do dinheiro (o extrato do dia mostra o
 * estorno de uma venda de outro caixa). A V5 criou {@code CHECK (valor_contado >= 0)} sem nome, e o nome
 * gerado é diferente no PostgreSQL e no H2: por isso esta migração é em Java e procura o nome no catálogo.
 * Se não achar exatamente uma restrição, falha (melhor parar do que deixar a regra antiga no banco).
 */
public class V10__ContadoNegativoForaDoDinheiro extends BaseJavaMigration {

    private static final String RESTRICOES_DO_CONTADO = """
            SELECT tc.constraint_name
              FROM information_schema.table_constraints tc
              JOIN information_schema.check_constraints cc
                ON cc.constraint_schema = tc.constraint_schema AND cc.constraint_name = tc.constraint_name
             WHERE tc.constraint_type = 'CHECK'
               AND upper(tc.table_schema) = upper(?)
               AND upper(tc.table_name) = 'CONFERENCIAS_CAIXA'
               AND upper(cc.check_clause) LIKE '%VALOR_CONTADO%'
               AND upper(cc.check_clause) NOT LIKE '%IS NOT NULL%'
            """;

    @Override
    public void migrate(Context context) throws Exception {
        Connection conexao = context.getConnection();
        List<String> nomes = new ArrayList<>();
        try (PreparedStatement ps = conexao.prepareStatement(RESTRICOES_DO_CONTADO)) {
            ps.setString(1, conexao.getSchema());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    nomes.add(rs.getString(1));
                }
            }
        }
        if (nomes.size() != 1) {
            throw new IllegalStateException(
                    "Esperava 1 CHECK de valor_contado em conferencias_caixa, achei " + nomes.size() + ": " + nomes);
        }
        try (Statement st = conexao.createStatement()) {
            st.execute("ALTER TABLE conferencias_caixa DROP CONSTRAINT \"" + nomes.get(0).replace("\"", "\"\"") + "\"");
            st.execute("ALTER TABLE conferencias_caixa ADD CONSTRAINT ck_conferencias_caixa_contado "
                    + "CHECK (forma_pagamento <> 'DINHEIRO' OR valor_contado >= 0)");
        }
    }
}
