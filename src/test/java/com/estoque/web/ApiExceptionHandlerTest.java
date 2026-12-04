package com.estoque.web;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ProblemDetail;

import static org.assertj.core.api.Assertions.assertThat;

/** AUDITORIA #19: violação de restrição do banco com mensagem própria, sem vazar o valor gravado. */
class ApiExceptionHandlerTest {

    private final ApiExceptionHandler handler = new ApiExceptionHandler();

    private ProblemDetail violacao(String mensagemDoBanco) {
        return handler.integridade(new DataIntegrityViolationException("could not execute statement",
                new RuntimeException(mensagemDoBanco)));
    }

    @Test
    void documentoDuplicadoNoPostgresENoH2() {
        ProblemDetail pg = violacao("ERROR: duplicate key value violates unique constraint \"uk_clientes_documento\"\n"
                + "  Detalhe: Key (documento)=(52998224725) already exists.");
        ProblemDetail h2 = violacao("Unique index or primary key violation: \"PUBLIC.UK_CLIENTES_DOCUMENTO_INDEX_6 ON "
                + "PUBLIC.CLIENTES(DOCUMENTO NULLS FIRST) VALUES ( /* 1 */ '52998224725' )\"");
        for (ProblemDetail pd : new ProblemDetail[]{pg, h2}) {
            assertThat(pd.getStatus()).isEqualTo(409);
            assertThat(pd.getDetail()).isEqualTo("Já existe um cliente com este CPF/CNPJ");
            assertThat(pd.toString()).doesNotContain("52998224725");
        }
    }

    @Test
    void cadaRestricaoConhecidaTemSuaMensagem() {
        assertThat(violacao("unique constraint \"uk_produtos_sku\"").getDetail()).contains("SKU");
        assertThat(violacao("unique constraint \"uk_produtos_codigo_barras\"").getDetail()).contains("código de barras");
        assertThat(violacao("unique constraint \"uk_usuarios_login\"").getDetail()).contains("login");
        assertThat(violacao("unique constraint \"uk_caixas_operador_aberto\"").getDetail()).contains("caixa aberto");
        assertThat(violacao("violates foreign key constraint \"fk_item_produto\"").getDetail()).contains("em uso");
    }

    @Test
    void restricaoDesconhecidaFicaComAMensagemGenerica() {
        assertThat(violacao("algo que o banco disse").getDetail())
                .isEqualTo("A operação viola uma restrição de dados (registro duplicado ou em uso).");
    }
}
