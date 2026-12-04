package com.estoque.web;

import com.estoque.dto.ProdutoRequest;
import com.estoque.exception.BusinessException;
import com.estoque.model.Perfil;
import com.estoque.model.UnidadeMedida;
import com.estoque.model.Usuario;
import com.estoque.repository.UsuarioRepository;
import com.estoque.service.IntegrationTestBase;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Cancelamento total e devolução parcial pela API: estorno do estoque, reembolso no caixa, auditoria e permissões. */
class DevolucaoIntegrationTest extends IntegrationTestBase {

    private static final String SENHA = "Balcao2026x";
    private static final RequestPostProcessor ADMIN = httpBasic("admin", "admin123");
    private static final RequestPostProcessor OP1 = httpBasic("op1", SENHA);
    private static final RequestPostProcessor OP2 = httpBasic("op2", SENHA);
    private static final RequestPostProcessor VENDEDOR = httpBasic("vendedor1", SENHA);
    private static final RequestPostProcessor ESTOQUISTA = httpBasic("estoquista1", SENHA);

    @Autowired UsuarioRepository usuarios;
    @Autowired PasswordEncoder encoder;
    @Autowired ObjectMapper json;

    private int chave;

    @BeforeEach
    void usuarios() {
        String hash = encoder.encode(SENHA);
        usuarios.save(new Usuario("op1", "Operador 1", hash, Perfil.CAIXA));
        usuarios.save(new Usuario("op2", "Operador 2", hash, Perfil.CAIXA));
        usuarios.save(new Usuario("vendedor1", "Vendedor", hash, Perfil.VENDAS));
        usuarios.save(new Usuario("estoquista1", "Estoquista", hash, Perfil.ESTOQUE));
    }

    // ---------- helpers ----------

    private ResultActions postJson(String url, RequestPostProcessor quem, String corpo, Object... vars)
            throws Exception {
        return mvc.perform(post(url, vars).with(quem).contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private long abrirCaixa(RequestPostProcessor quem, String fundo) throws Exception {
        return corpo(postJson("/api/caixas/abrir", quem, "{\"fundoTroco\":" + fundo + "}")
                .andExpect(status().isCreated())).get("id").asLong();
    }

    private JsonNode vender(RequestPostProcessor quem, String corpo) throws Exception {
        return corpo(mvc.perform(post("/api/vendas").with(quem).header("Idempotency-Key", "venda-" + (++chave) + "-x")
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isCreated()));
    }

    private static String itemEPagamentos(long produto, String qtd, String pagamentos) {
        return "{\"itens\":[{\"produtoId\":%d,\"quantidade\":%s}],\"pagamentos\":%s}".formatted(produto, qtd, pagamentos);
    }

    private ResultActions cancelar(long venda, RequestPostProcessor quem, String corpo) throws Exception {
        return postJson("/api/vendas/{id}/cancelar", quem, corpo, venda);
    }

    private ResultActions devolver(long venda, RequestPostProcessor quem, String corpo) throws Exception {
        return postJson("/api/vendas/{id}/devolucoes", quem, corpo, venda);
    }

    private ResultActions fechar(long caixa, RequestPostProcessor quem, String contagens) throws Exception {
        return postJson("/api/caixas/{id}/fechar", quem, "{\"contagens\":" + contagens + "}", caixa);
    }

    private JsonNode corpo(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private int contar(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    private int entradasDaVenda(long venda) {
        return contar("SELECT COUNT(*) FROM movimentacoes_estoque WHERE tipo = 'ENTRADA' AND origem = 'VENDA' "
                + "AND venda_id = ?", venda);
    }

    private List<Map<String, Object>> auditoria(long venda) {
        return jdbc.queryForList("SELECT acao, usuario_login, valor_anterior, valor_novo, detalhe FROM auditoria "
                + "WHERE entidade = 'VENDA' AND entidade_id = ? ORDER BY id", venda);
    }

    private static BigDecimal conferenciaEsperada(JsonNode caixa, String forma) {
        for (JsonNode c : caixa.get("conferencias")) {
            if (c.get("forma").asText().equals(forma)) {
                return c.get("valorEsperado").decimalValue();
            }
        }
        throw new AssertionError(forma);
    }

    // ---------- cancelamento ----------

    /** Auditoria #38: com a unidade trocada depois da venda, o estorno validava contra a unidade nova. */
    @Test
    void unidadeDeProdutoJaVendidoNaoMudaECancelamentoContinuaPossivel() throws Exception {
        long fio = produtoService.criar(new ProdutoRequest("FIO-U", "Fio", null, new BigDecimal("1.00"),
                new BigDecimal("10.00"), null, UnidadeMedida.KG)).id();
        entrada(fio, "10");
        abrirCaixa(OP1, "0");
        long id = vender(OP1, itemEPagamentos(fio, "1.5", "[{\"forma\":\"DINHEIRO\",\"valor\":15}]")).get("id").asLong();
        entrada(fio, "0.5"); // saldo inteiro (9): antes, a troca de unidade era aceita

        assertThatThrownBy(() -> produtoService.atualizar(fio, new ProdutoRequest("FIO-U", "Fio", null,
                new BigDecimal("1.00"), new BigDecimal("10.00"), null, UnidadeMedida.UN)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("já foi vendido");

        cancelar(id, ADMIN, "{\"motivo\":\"Cliente desistiu\"}").andExpect(status().isOk());
        assertSaldo(fio, "10.5");
    }

    @Test
    void cancelamentoDevolveOEstoqueComEntradaLigadaAVendaSemApagarAVenda() throws Exception {
        long parafuso = produto("PAR-1", "10.00", "25.00", 10);
        long porca = produto("POR-1", "1.00", "2.00", 50);
        abrirCaixa(OP1, "100");
        JsonNode venda = vender(OP1, """
                {"itens":[{"produtoId":%d,"quantidade":3},{"produtoId":%d,"quantidade":10}],
                 "pagamentos":[{"forma":"PIX","valor":95}]}""".formatted(parafuso, porca));
        long id = venda.get("id").asLong();
        assertSaldo(parafuso, "7");

        cancelar(id, ADMIN, "{\"motivo\":\"Cliente desistiu da compra\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.numero").value(1))
                .andExpect(jsonPath("$.status").value("CANCELADA"))
                .andExpect(jsonPath("$.total").value(95.00))
                .andExpect(jsonPath("$.valorDevolvido").value(95.00))
                .andExpect(jsonPath("$.itens[0].quantidadeDevolvida").value(3))
                .andExpect(jsonPath("$.devolucoes.length()").value(1))
                .andExpect(jsonPath("$.devolucoes[0].tipo").value("CANCELAMENTO"))
                .andExpect(jsonPath("$.devolucoes[0].motivo").value("Cliente desistiu da compra"))
                .andExpect(jsonPath("$.devolucoes[0].usuario").value("admin"))
                .andExpect(jsonPath("$.devolucoes[0].reembolsos[0].forma").value("PIX"))
                .andExpect(jsonPath("$.devolucoes[0].reembolsos[0].valor").value(95.00));

        assertSaldo(parafuso, "10");
        assertSaldo(porca, "50");
        assertThat(entradasDaVenda(id)).isEqualTo(2);
        // a venda original continua lá, com itens e pagamentos como foram
        mvc.perform(get("/api/vendas/{id}", id).with(OP1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELADA"))
                .andExpect(jsonPath("$.itens.length()").value(2))
                .andExpect(jsonPath("$.pagamentos[0].valor").value(95.00));
        assertThat(contar("SELECT COUNT(*) FROM itens_venda WHERE venda_id = ?", id)).isEqualTo(2);
        // kardex: a entrada aponta para a venda
        mvc.perform(get("/api/produtos/{id}/movimentacoes", parafuso).with(ADMIN))
                .andExpect(jsonPath("$.content[0].tipo").value("ENTRADA"))
                .andExpect(jsonPath("$.content[0].origem").value("VENDA"))
                .andExpect(jsonPath("$.content[0].vendaId").value(id))
                .andExpect(jsonPath("$.content[0].observacao").value(containsString("Cliente desistiu")));

        List<Map<String, Object>> registros = auditoria(id);
        assertThat(registros).hasSize(1);
        assertThat(registros.get(0).get("ACAO")).isEqualTo("CANCELAMENTO_VENDA");
        assertThat(registros.get(0).get("USUARIO_LOGIN")).isEqualTo("admin");
        assertThat(registros.get(0).get("VALOR_ANTERIOR")).isEqualTo("CONCLUIDA");
        assertThat(registros.get(0).get("VALOR_NOVO")).isEqualTo("CANCELADA");
        assertThat((String) registros.get(0).get("DETALHE")).contains("Cliente desistiu da compra").contains("R$ 95,00");
    }

    @Test
    void vendaCanceladaNaoCancelaDeNovoNemAceitaDevolucao() throws Exception {
        long parafuso = produto("PAR-1", "10.00", "25.00", 10);
        abrirCaixa(OP1, "100");
        long id = vender(OP1, itemEPagamentos(parafuso, "2", "[{\"forma\":\"PIX\",\"valor\":50}]")).get("id").asLong();
        cancelar(id, ADMIN, "{\"motivo\":\"Erro\"}").andExpect(status().isOk());

        cancelar(id, ADMIN, "{\"motivo\":\"De novo\"}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(containsString("CANCELADA")));
        devolver(id, ADMIN, "{\"motivo\":\"x\",\"itens\":[{\"produtoId\":%d,\"quantidade\":1}]}".formatted(parafuso))
                .andExpect(status().isUnprocessableEntity());

        assertSaldo(parafuso, "10"); // devolvido uma vez só
        assertThat(entradasDaVenda(id)).isEqualTo(1);
    }

    // ---------- devolução parcial ----------

    @Test
    void devolucaoParcialDevolveSoOQueVoltou() throws Exception {
        long fio = produtoService.criar(new ProdutoRequest("FIO-1", "Fio 2,5mm", null, new BigDecimal("20"),
                new BigDecimal("40.00"), null, UnidadeMedida.KG)).id();
        entrada(fio, "5");
        long parafuso = produto("PAR-1", "10.00", "25.00", 10);
        abrirCaixa(OP1, "100");
        long id = vender(OP1, """
                {"itens":[{"produtoId":%d,"quantidade":1.5},{"produtoId":%d,"quantidade":2}],
                 "pagamentos":[{"forma":"DEBITO","valor":110}]}""".formatted(fio, parafuso)).get("id").asLong();

        devolver(id, ADMIN, "{\"motivo\":\"Sobrou na obra\",\"itens\":[{\"produtoId\":%d,\"quantidade\":0.250}]}"
                .formatted(fio))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONCLUIDA"))
                .andExpect(jsonPath("$.valorDevolvido").value(10.00))
                .andExpect(jsonPath("$.itens[0].quantidadeDevolvida").value(0.25))
                .andExpect(jsonPath("$.itens[1].quantidadeDevolvida").value(0))
                .andExpect(jsonPath("$.devolucoes[0].tipo").value("DEVOLUCAO"))
                .andExpect(jsonPath("$.devolucoes[0].itens[0].sku").value("FIO-1"))
                .andExpect(jsonPath("$.devolucoes[0].reembolsos[0].forma").value("DEBITO"));

        assertSaldo(fio, "3.750"); // 5 - 1,5 + 0,25
        assertSaldo(parafuso, "8");
        assertThat(entradasDaVenda(id)).isEqualTo(1);
        List<Map<String, Object>> registros = auditoria(id);
        assertThat(registros).hasSize(1);
        assertThat(registros.get(0).get("ACAO")).isEqualTo("DEVOLUCAO_VENDA");
        assertThat(registros.get(0).get("VALOR_ANTERIOR")).isEqualTo("0.00");
        assertThat(registros.get(0).get("VALOR_NOVO")).isEqualTo("10.00");
        assertThat((String) registros.get(0).get("DETALHE")).contains("Sobrou na obra").contains("FIO-1 x 0,25 KG");
    }

    /** Duas devoluções e depois o cancelamento do resto: o devolvido fecha no centavo com o total pago. */
    @Test
    void devolucoesECancelamentoDoRestoFechamNoTotal() throws Exception {
        long parafuso = produto("PAR-1", "10.00", "10.00", 10);
        abrirCaixa(OP1, "100");
        // 3 x 10 = 30 - 1 de desconto = 29
        long id = vender(OP1, "{\"itens\":[{\"produtoId\":%d,\"quantidade\":3}],\"desconto\":1,"
                .formatted(parafuso) + "\"pagamentos\":[{\"forma\":\"PIX\",\"valor\":29}]}").get("id").asLong();
        String umItem = "{\"motivo\":\"Defeito\",\"itens\":[{\"produtoId\":%d,\"quantidade\":1}]}".formatted(parafuso);

        devolver(id, ADMIN, umItem).andExpect(jsonPath("$.devolucoes[0].valor").value(9.67));
        devolver(id, ADMIN, umItem).andExpect(jsonPath("$.devolucoes[1].valor").value(9.67));
        cancelar(id, ADMIN, "{\"motivo\":\"Cliente devolveu o resto\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.devolucoes[2].valor").value(9.66))
                .andExpect(jsonPath("$.valorDevolvido").value(29.00))
                .andExpect(jsonPath("$.status").value("CANCELADA"));

        assertSaldo(parafuso, "10");
        assertThat(entradasDaVenda(id)).isEqualTo(3);
        assertThat(auditoria(id)).extracting(r -> r.get("ACAO"))
                .containsExactly("DEVOLUCAO_VENDA", "DEVOLUCAO_VENDA", "CANCELAMENTO_VENDA");
    }

    @Test
    void devolverMaisQueOVendidoDa422ENadaMuda() throws Exception {
        long parafuso = produto("PAR-1", "10.00", "25.00", 10);
        abrirCaixa(OP1, "100");
        long id = vender(OP1, itemEPagamentos(parafuso, "2", "[{\"forma\":\"PIX\",\"valor\":50}]")).get("id").asLong();

        devolver(id, ADMIN, "{\"motivo\":\"x\",\"itens\":[{\"produtoId\":%d,\"quantidade\":3}]}".formatted(parafuso))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(containsString("maior que o que resta para devolver")));

        assertSaldo(parafuso, "8");
        assertThat(entradasDaVenda(id)).isZero();
        assertThat(contar("SELECT COUNT(*) FROM devolucoes")).isZero();
        assertThat(auditoria(id)).isEmpty();
    }

    @Test
    void pedidoDeDevolucaoInvalido() throws Exception {
        long parafuso = produto("PAR-1", "10.00", "25.00", 10);
        long outro = produto("OUT-1", "1.00", "2.00", 10);
        abrirCaixa(OP1, "100");
        long id = vender(OP1, itemEPagamentos(parafuso, "2", "[{\"forma\":\"PIX\",\"valor\":50}]")).get("id").asLong();

        devolver(id, ADMIN, "{\"motivo\":\"x\",\"itens\":[{\"produtoId\":%d,\"quantidade\":1}]}".formatted(outro))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(containsString("não está na venda")));
        devolver(id, ADMIN, "{\"motivo\":\"x\",\"itens\":[{\"produtoId\":%d,\"quantidade\":1},{\"produtoId\":%d,\"quantidade\":1}]}"
                .formatted(parafuso, parafuso))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.itens").exists());
        devolver(id, ADMIN, "{\"motivo\":\"x\",\"itens\":[]}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.itens").exists());
        cancelar(999_999, ADMIN, "{\"motivo\":\"x\"}").andExpect(status().isNotFound());
        assertSaldo(parafuso, "8");
    }

    // ---------- motivo e permissão ----------

    @Test
    void motivoEhObrigatorio() throws Exception {
        long parafuso = produto("PAR-1", "10.00", "25.00", 10);
        abrirCaixa(OP1, "100");
        long id = vender(OP1, itemEPagamentos(parafuso, "2", "[{\"forma\":\"PIX\",\"valor\":50}]")).get("id").asLong();

        cancelar(id, ADMIN, "{\"motivo\":\"   \"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.motivo").exists());
        cancelar(id, ADMIN, "{}").andExpect(status().isBadRequest());
        devolver(id, ADMIN, "{\"itens\":[{\"produtoId\":%d,\"quantidade\":1}]}".formatted(parafuso))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.motivo").exists());

        assertSaldo(parafuso, "8");
        assertThat(contar("SELECT COUNT(*) FROM devolucoes")).isZero();
    }

    /** Só o ADMIN cancela ou devolve: nem quem fez a venda, nem VENDAS, nem ESTOQUE. */
    @Test
    void somenteAdminCancelaOuDevolve() throws Exception {
        long parafuso = produto("PAR-1", "10.00", "25.00", 10);
        abrirCaixa(OP1, "100");
        long id = vender(OP1, itemEPagamentos(parafuso, "2", "[{\"forma\":\"PIX\",\"valor\":50}]")).get("id").asLong();
        String cancelamento = "{\"motivo\":\"Tentativa\"}";
        String devolucao = "{\"motivo\":\"Tentativa\",\"itens\":[{\"produtoId\":%d,\"quantidade\":1}]}".formatted(parafuso);

        for (RequestPostProcessor quem : List.of(OP1, OP2, VENDEDOR, ESTOQUISTA)) {
            cancelar(id, quem, cancelamento).andExpect(status().isForbidden());
            devolver(id, quem, devolucao).andExpect(status().isForbidden());
        }

        assertSaldo(parafuso, "8");
        assertThat(contar("SELECT COUNT(*) FROM devolucoes")).isZero();
        mvc.perform(get("/api/vendas/{id}", id).with(OP1)).andExpect(jsonPath("$.status").value("CONCLUIDA"));
    }

    // ---------- reembolso e caixa ----------

    /** Cancelamento com o caixa da venda aberto: o dinheiro sai da gaveta dele e o fechamento confere. */
    @Test
    void reembolsoEmDinheiroSaiDoCaixaDaVendaEEntraNoFechamento() throws Exception {
        long parafuso = produto("PAR-1", "10.00", "40.00", 10);
        long caixa = abrirCaixa(OP1, "100");
        long id = vender(OP1, itemEPagamentos(parafuso, "2", "[{\"forma\":\"DINHEIRO\",\"valor\":100}]"))
                .get("id").asLong(); // 80, troco 20
        vender(OP1, itemEPagamentos(parafuso, "1", "[{\"forma\":\"PIX\",\"valor\":40}]"));

        cancelar(id, ADMIN, "{\"motivo\":\"Cliente desistiu\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.devolucoes[0].caixaId").value(caixa))
                .andExpect(jsonPath("$.devolucoes[0].reembolsos[0].forma").value("DINHEIRO"))
                .andExpect(jsonPath("$.devolucoes[0].reembolsos[0].valor").value(80.00));

        // dinheiro: 100 de fundo + 80 da venda - 80 do reembolso; PIX: a outra venda
        JsonNode fechado = corpo(fechar(caixa, OP1,
                "[{\"forma\":\"DINHEIRO\",\"valorContado\":100},{\"forma\":\"PIX\",\"valorContado\":40}]")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.diferenca").value(0)));
        assertThat(conferenciaEsperada(fechado, "DINHEIRO")).isEqualByComparingTo("100");
        assertThat(conferenciaEsperada(fechado, "PIX")).isEqualByComparingTo("40");
    }

    @Test
    void caixaDaVendaFechadoReembolsoSaiDoCaixaDoAdmin() throws Exception {
        long parafuso = produto("PAR-1", "10.00", "25.00", 10);
        long caixaOp1 = abrirCaixa(OP1, "0");
        long id = vender(OP1, itemEPagamentos(parafuso, "2", "[{\"forma\":\"PIX\",\"valor\":50}]")).get("id").asLong();
        fechar(caixaOp1, OP1, "[{\"forma\":\"PIX\",\"valorContado\":50}]").andExpect(status().isOk());

        // ADMIN sem caixa aberto: não há de onde tirar o reembolso
        cancelar(id, ADMIN, "{\"motivo\":\"Defeito\"}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(containsString("abra um caixa")));
        assertSaldo(parafuso, "8");

        long caixaAdmin = abrirCaixa(ADMIN, "0");
        cancelar(id, ADMIN, "{\"motivo\":\"Defeito\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.devolucoes[0].caixaId").value(caixaAdmin));
        assertSaldo(parafuso, "10");

        // o caixa já fechado não muda; o do ADMIN fecha com o estorno de PIX, contado como o extrato
        // mostra (-50), sem sobra falsa (auditoria #39)
        JsonNode fechado = corpo(fechar(caixaAdmin, ADMIN,
                "[{\"forma\":\"DINHEIRO\",\"valorContado\":0},{\"forma\":\"PIX\",\"valorContado\":-50}]")
                .andExpect(status().isOk()));
        assertThat(conferenciaEsperada(fechado, "PIX")).isEqualByComparingTo("-50");
        assertThat(fechado.get("diferenca").decimalValue()).isEqualByComparingTo("0");
    }

    @Test
    void reembolsoEmDinheiroNaoPassaDoQueHaNaGaveta() throws Exception {
        long parafuso = produto("PAR-1", "10.00", "40.00", 10);
        long caixa = abrirCaixa(OP1, "0");
        long id = vender(OP1, itemEPagamentos(parafuso, "2", "[{\"forma\":\"DINHEIRO\",\"valor\":80}]"))
                .get("id").asLong();
        postJson("/api/caixas/{id}/sangria", OP1, "{\"valor\":50,\"motivo\":\"Cofre\"}", caixa)
                .andExpect(status().isOk()); // sobram 30 na gaveta

        cancelar(id, ADMIN, "{\"motivo\":\"Defeito\"}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(containsString("Dinheiro insuficiente no caixa")));

        assertSaldo(parafuso, "8");
        assertThat(contar("SELECT COUNT(*) FROM devolucoes")).isZero();
        mvc.perform(get("/api/vendas/{id}", id).with(ADMIN)).andExpect(jsonPath("$.status").value("CONCLUIDA"));
    }

    @Test
    void reembolsoInformadoPrecisaFecharComOValor() throws Exception {
        long parafuso = produto("PAR-1", "10.00", "10.00", 10);
        abrirCaixa(OP1, "100");
        long id = vender(OP1, itemEPagamentos(parafuso, "3",
                "[{\"forma\":\"PIX\",\"valor\":20},{\"forma\":\"DINHEIRO\",\"valor\":10}]")).get("id").asLong();
        String umItem = "{\"motivo\":\"Defeito\",\"itens\":[{\"produtoId\":%d,\"quantidade\":1}]%s}";

        devolver(id, ADMIN, umItem.formatted(parafuso, ""))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(containsString("Informe como o valor")));
        devolver(id, ADMIN, umItem.formatted(parafuso, ",\"reembolsos\":[{\"forma\":\"PIX\",\"valor\":5}]"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(containsString("somam R$ 5,00")));
        devolver(id, ADMIN, umItem.formatted(parafuso,
                ",\"reembolsos\":[{\"forma\":\"PIX\",\"valor\":5},{\"forma\":\"PIX\",\"valor\":5}]"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.reembolsos").exists());
        devolver(id, ADMIN, umItem.formatted(parafuso,
                ",\"reembolsos\":[{\"forma\":\"PIX\",\"valor\":6},{\"forma\":\"DINHEIRO\",\"valor\":4}]"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.devolucoes[0].reembolsos.length()").value(2));
        assertSaldo(parafuso, "8");
    }

    // ---------- comprovante ----------

    @Test
    void comprovanteNaoFiscalComItensPagamentosETroco() throws Exception {
        long id0 = produtoService.criar(new ProdutoRequest("PAR-1", "Parafuso <b>sextavado</b>", null,
                new BigDecimal("1"), new BigDecimal("2.50"), null, null)).id();
        entrada(id0, 100);
        abrirCaixa(OP1, "100");
        long id = vender(OP1, """
                {"itens":[{"produtoId":%d,"quantidade":4,"desconto":0.5}],"desconto":0.5,
                 "pagamentos":[{"forma":"DINHEIRO","valor":10}]}""".formatted(id0)).get("id").asLong();

        mvc.perform(get("/api/vendas/{id}/comprovante", id).with(OP1))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andExpect(header().string("Content-Security-Policy", containsString("default-src 'none'")))
                // #59: aberto direto numa aba, o cupom fica isolado e não pode ser embutido por outro site
                .andExpect(header().string("Content-Security-Policy", containsString("sandbox")))
                .andExpect(header().string("Content-Security-Policy", containsString("frame-ancestors 'none'")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().string(containsString("Venda nº 1")))
                .andExpect(content().string(containsString("Parafuso &lt;b&gt;sextavado&lt;/b&gt;")))
                .andExpect(content().string(not(containsString("<b>sextavado"))))
                .andExpect(content().string(containsString("4,000 UN x R$ 2,50")))
                .andExpect(content().string(containsString("R$ 9,00"))) // total: 10 - 0,50 - 0,50 (10%, no limite)
                .andExpect(content().string(containsString("Troco")))
                .andExpect(content().string(containsString("R$ 1,00")))
                .andExpect(content().string(containsString("SEM VALOR FISCAL")))
                .andExpect(content().string(containsString("não possui valor fiscal")))
                .andExpect(content().string(containsString("@page { size: 80mm ")))
                .andExpect(content().string(not(containsString("VENDA CANCELADA"))));

        cancelar(id, ADMIN, "{\"motivo\":\"Erro\"}").andExpect(status().isOk());
        mvc.perform(get("/api/vendas/{id}/comprovante", id).with(ADMIN))
                .andExpect(content().string(containsString("VENDA CANCELADA")));
        // comprovante segue a regra da consulta: o CAIXA não vê venda alheia
        mvc.perform(get("/api/vendas/{id}/comprovante", id).with(OP2)).andExpect(status().isNotFound());
    }
}
