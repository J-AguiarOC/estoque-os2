package com.estoque.web;

import com.estoque.dto.ProdutoRequest;
import com.estoque.dto.VendaRequest;
import com.estoque.model.FormaPagamento;
import com.estoque.model.Perfil;
import com.estoque.model.UnidadeMedida;
import com.estoque.model.Usuario;
import com.estoque.repository.UsuarioRepository;
import com.estoque.service.IntegrationTestBase;
import com.estoque.service.VendaService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * POST /api/vendas ponta a ponta, com usuários reais (httpBasic) e o caixa da etapa 4B.
 * Cobre os cenários de aceite 1, 2, 3 e 7 do escopo (seção 9).
 */
class VendaIntegrationTest extends IntegrationTestBase {

    private static final String SENHA = "Balcao2026x";
    private static final RequestPostProcessor ADMIN = httpBasic("admin", "admin123");
    private static final RequestPostProcessor OP1 = httpBasic("op1", SENHA);
    private static final RequestPostProcessor OP2 = httpBasic("op2", SENHA);
    private static final RequestPostProcessor VENDEDOR = httpBasic("vendedor1", SENHA);

    @Autowired UsuarioRepository usuarios;
    @Autowired PasswordEncoder encoder;
    @Autowired ObjectMapper json;
    @Autowired VendaService vendaService;

    private String hash;

    @BeforeEach
    void usuarios() {
        hash = encoder.encode(SENHA);
        usuarios.save(new Usuario("op1", "Operador 1", hash, Perfil.CAIXA));
        usuarios.save(new Usuario("op2", "Operador 2", hash, Perfil.CAIXA));
        usuarios.save(new Usuario("vendedor1", "Vendedor", hash, Perfil.VENDAS));
    }

    // ---------- helpers ----------

    private long abrirCaixa(RequestPostProcessor quem, String fundo) throws Exception {
        String corpo = mvc.perform(post("/api/caixas/abrir").with(quem).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fundoTroco\":" + fundo + "}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(corpo).get("id").asLong();
    }

    private ResultActions vender(RequestPostProcessor quem, String chave, String corpo) throws Exception {
        var req = post("/api/vendas").with(quem).contentType(MediaType.APPLICATION_JSON).content(corpo);
        if (chave != null) {
            req.header("Idempotency-Key", chave);
        }
        return mvc.perform(req);
    }

    /** Corpo com um item e um pagamento. */
    private static String simples(long produto, String qtd, FormaPagamento forma, String valor) {
        return "{\"itens\":[{\"produtoId\":%d,\"quantidade\":%s}],\"pagamentos\":[{\"forma\":\"%s\",\"valor\":%s}]}"
                .formatted(produto, qtd, forma, valor);
    }

    private JsonNode corpo(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private int contar(String sql) {
        return jdbc.queryForObject(sql, Integer.class);
    }

    private int vendasGravadas() {
        return contar("SELECT COUNT(*) FROM vendas");
    }

    private int saidasPorVenda() {
        return contar("SELECT COUNT(*) FROM movimentacoes_estoque WHERE origem = 'VENDA'");
    }

    private long ultimoNumero() {
        return jdbc.queryForObject("SELECT ultimo_valor FROM sequencias WHERE nome = 'VENDA'", Long.class);
    }

    private List<String> auditoriaDeVendas() {
        return jdbc.queryForList("SELECT acao FROM auditoria WHERE entidade = 'VENDA' ORDER BY id", String.class);
    }

    private <T> T como(String login, Perfil perfil, Callable<T> acao) throws Exception {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                login, null, List.of(new SimpleGrantedAuthority("ROLE_" + perfil.name()))));
        try {
            return acao.call();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    // ---------- cenário 1: venda ok ----------

    @Test
    void vendaComTresItensEPagamentoMistoBaixaOEstoqueEGravaTudo() throws Exception {
        long parafuso = produto("PAR-1", "10.00", "25.00", 10);
        long fio = produtoService.criar(new ProdutoRequest("FIO-1", "Fio 2,5mm", null, new BigDecimal("20"),
                new BigDecimal("40.00"), null, UnidadeMedida.KG)).id();
        entrada(fio, "3");
        long bucha = produto("BUC-1", "1.00", "3.99", 5);
        abrirCaixa(OP1, "100");

        // 50,00 + 50,00 + (11,97 - 1,97) = 110,00 - 5,00 na venda = 105,00; PIX 50 + dinheiro 60 -> troco 5
        JsonNode venda = corpo(vender(OP1, "venda-0001", """
                {"itens":[{"produtoId":%d,"quantidade":2},
                          {"produtoId":%d,"quantidade":1.250},
                          {"produtoId":%d,"quantidade":3,"desconto":1.97}],
                 "desconto":5,
                 "pagamentos":[{"forma":"PIX","valor":50},{"forma":"DINHEIRO","valor":60}]}"""
                .formatted(parafuso, fio, bucha))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", matchesPattern(".*/api/vendas/\\d+$")))
                .andExpect(jsonPath("$.numero").value(1))
                .andExpect(jsonPath("$.operador").value("op1"))
                .andExpect(jsonPath("$.status").value("CONCLUIDA"))
                .andExpect(jsonPath("$.subtotal").value(111.97))
                .andExpect(jsonPath("$.descontoItens").value(1.97))
                .andExpect(jsonPath("$.descontoVenda").value(5.00))
                .andExpect(jsonPath("$.total").value(105.00))
                .andExpect(jsonPath("$.troco").value(5.00))
                .andExpect(jsonPath("$.itens.length()").value(3))
                .andExpect(jsonPath("$.itens[1].unidade").value("KG"))
                .andExpect(jsonPath("$.itens[2].total").value(10.00))
                .andExpect(jsonPath("$.pagamentos[1].forma").value("DINHEIRO"))
                .andExpect(jsonPath("$.pagamentos[1].valor").value(55.00))
                .andExpect(jsonPath("$.pagamentos[1].valorRecebido").value(60.00)));
        long id = venda.get("id").asLong();

        assertSaldo(parafuso, "8");
        assertSaldo(fio, "1.750");
        assertSaldo(bucha, "2");
        assertThat(contar("SELECT COUNT(*) FROM movimentacoes_estoque WHERE origem = 'VENDA' AND tipo = 'SAIDA' "
                + "AND venda_id = " + id)).isEqualTo(3);
        assertThat(auditoriaDeVendas()).isEmpty(); // desconto de 6,2% está dentro do limite de 10%

        // preço gravado na venda: mudar o cadastro depois não muda a venda
        produtoService.atualizar(parafuso, new ProdutoRequest("PAR-1", "Parafuso novo nome", null,
                new BigDecimal("10"), new BigDecimal("30.00"), null, null));
        mvc.perform(get("/api/vendas/{id}", id).with(OP1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itens[0].nome").value("Produto PAR-1"))
                .andExpect(jsonPath("$.itens[0].precoUnitario").value(25.00))
                .andExpect(jsonPath("$.itens[0].precoTabela").value(25.00))
                .andExpect(jsonPath("$.total").value(105.00));
    }

    // ---------- cenário 2: estoque insuficiente ----------

    @Test
    void estoqueInsuficienteRecusaAVendaInteiraSemBaixarNada() throws Exception {
        long parafuso = produto("PAR-1", "10.00", "25.00", 10);
        long porca = produto("POR-1", "1.00", "2.00", 1);
        abrirCaixa(OP1, "100");

        vender(OP1, "venda-0001", """
                {"itens":[{"produtoId":%d,"quantidade":2},{"produtoId":%d,"quantidade":3}],
                 "pagamentos":[{"forma":"PIX","valor":56}]}""".formatted(parafuso, porca))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(containsString("Estoque insuficiente")))
                .andExpect(jsonPath("$.detail").value(containsString("POR-1")))
                .andExpect(jsonPath("$.detail").value(containsString("disponível 1,000 UN, necessário 3,000 UN")));

        assertSaldo(parafuso, "10");
        assertSaldo(porca, "1");
        assertThat(vendasGravadas()).isZero();
        assertThat(saidasPorVenda()).isZero();
        assertThat(ultimoNumero()).isZero(); // a venda recusada não consome número
    }

    /** A tela de venda destaca cada item em falta pela lista "faltas" do Problem Details. */
    @Test
    void estoqueInsuficienteListaCadaFaltaComDisponivelENecessario() throws Exception {
        long parafuso = produto("PAR-1", "10.00", "25.00", 2);
        long porca = produto("POR-1", "1.00", "2.00", 1);
        long arruela = produto("ARR-1", "0.10", "0.50", 100);
        abrirCaixa(OP1, "100");

        vender(OP1, "venda-0001", """
                {"itens":[{"produtoId":%d,"quantidade":5},{"produtoId":%d,"quantidade":3},{"produtoId":%d,"quantidade":10}],
                 "pagamentos":[{"forma":"PIX","valor":136}]}""".formatted(parafuso, porca, arruela))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(containsString("Estoque insuficiente")))
                .andExpect(jsonPath("$.faltas.length()").value(2))
                .andExpect(jsonPath("$.faltas[0].produtoId").value(parafuso))
                .andExpect(jsonPath("$.faltas[0].sku").value("PAR-1"))
                .andExpect(jsonPath("$.faltas[0].nome").value("Produto PAR-1"))
                .andExpect(jsonPath("$.faltas[0].unidade").value("UN"))
                .andExpect(jsonPath("$.faltas[0].disponivel").value(2))
                .andExpect(jsonPath("$.faltas[0].necessario").value(5))
                .andExpect(jsonPath("$.faltas[1].produtoId").value(porca))
                .andExpect(jsonPath("$.faltas[1].disponivel").value(1))
                .andExpect(jsonPath("$.faltas[1].necessario").value(3));
    }

    @Test
    void numeracaoNaoTemLacunasDepoisDeVendaRecusada() throws Exception {
        long parafuso = produto("PAR-1", "10.00", "25.00", 3);
        abrirCaixa(OP1, "100");

        vender(OP1, "venda-0001", simples(parafuso, "1", FormaPagamento.PIX, "25"))
                .andExpect(jsonPath("$.numero").value(1));
        vender(OP1, "venda-0002", simples(parafuso, "5", FormaPagamento.PIX, "125"))
                .andExpect(status().isUnprocessableEntity());
        vender(OP1, "venda-0003", simples(parafuso, "1", FormaPagamento.PIX, "25"))
                .andExpect(jsonPath("$.numero").value(2));
    }

    // ---------- pagamento ----------

    @Test
    void pagamentoInsuficienteDa422ENadaEhGravado() throws Exception {
        long parafuso = produto("PAR-1", "10.00", "25.00", 10);
        abrirCaixa(OP1, "100");

        vender(OP1, "venda-0001", """
                {"itens":[{"produtoId":%d,"quantidade":2}],
                 "pagamentos":[{"forma":"PIX","valor":20},{"forma":"DINHEIRO","valor":29.99}]}""".formatted(parafuso))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(containsString("Pagamento insuficiente")));

        assertSaldo(parafuso, "10");
        assertThat(vendasGravadas()).isZero();
        assertThat(ultimoNumero()).isZero();
    }

    @Test
    void trocoSoSaiDoDinheiro() throws Exception {
        long parafuso = produto("PAR-1", "10.00", "25.00", 10);
        abrirCaixa(OP1, "100");

        vender(OP1, "venda-0001", simples(parafuso, "1", FormaPagamento.CREDITO, "30"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(containsString("troco só em dinheiro")));
        vender(OP1, "venda-0002", """
                {"itens":[{"produtoId":%d,"quantidade":1}],
                 "pagamentos":[{"forma":"DINHEIRO","valor":10},{"forma":"DINHEIRO","valor":20}]}""".formatted(parafuso))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.pagamentos").exists());
        assertThat(vendasGravadas()).isZero();
    }

    // ---------- cenário 3: concorrência ----------

    /** Vários caixas vendem o último item ao mesmo tempo: só uma venda conclui. */
    @Test
    void vendasSimultaneasDoUltimoItemSoUmaConclui() throws Exception {
        long ultimo = produto("ULT-1", "10.00", "25.00", 1);
        int caixas = 5;
        for (int i = 3; i <= caixas; i++) {
            usuarios.save(new Usuario("op" + i, "Operador " + i, hash, Perfil.CAIXA));
        }
        for (int i = 1; i <= caixas; i++) {
            abrirCaixa(httpBasic("op" + i, SENHA), "100");
        }
        VendaRequest pedido = new VendaRequest(
                List.of(new VendaRequest.Item(ultimo, BigDecimal.ONE, null, null)), null,
                List.of(new VendaRequest.Pagamento(FormaPagamento.PIX, new BigDecimal("25"))));

        ExecutorService pool = Executors.newFixedThreadPool(caixas);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Boolean>> resultados = new ArrayList<>();
        for (int i = 1; i <= caixas; i++) {
            String login = "op" + i;
            resultados.add(pool.submit(() -> como(login, Perfil.CAIXA, () -> {
                largada.await();
                try {
                    vendaService.finalizar("venda-" + login, pedido);
                    return true;
                } catch (RuntimeException e) {
                    return false;
                }
            })));
        }
        largada.countDown();
        int sucessos = 0;
        for (Future<Boolean> f : resultados) {
            if (f.get(30, TimeUnit.SECONDS)) {
                sucessos++;
            }
        }
        pool.shutdown();

        assertThat(sucessos).isEqualTo(1);
        assertSaldo(ultimo, "0");
        assertThat(vendasGravadas()).isEqualTo(1);
        assertThat(saidasPorVenda()).isEqualTo(1);
        assertThat(ultimoNumero()).isEqualTo(1);
    }

    // ---------- cenário 7: duplo clique / reenvio ----------

    @Test
    void reenvioComAMesmaChaveDevolveAMesmaVendaSemBaixarDeNovo() throws Exception {
        long parafuso = produto("PAR-1", "10.00", "25.00", 10);
        abrirCaixa(OP1, "100");
        String pedido = simples(parafuso, "2", FormaPagamento.DINHEIRO, "50.00");

        JsonNode primeira = corpo(vender(OP1, "clique-abc-123", pedido).andExpect(status().isCreated()));
        // mesmo conteúdo, escrito diferente (50 em vez de 50.00): continua sendo o mesmo pedido
        JsonNode segunda = corpo(vender(OP1, "clique-abc-123", pedido.replace("50.00", "50"))
                .andExpect(status().isOk())
                .andExpect(header().string(VendaController.REENVIO, "true")));

        assertThat(segunda.get("id")).isEqualTo(primeira.get("id"));
        assertThat(segunda.get("numero").asLong()).isEqualTo(1);
        assertSaldo(parafuso, "8");
        assertThat(vendasGravadas()).isEqualTo(1);
        assertThat(saidasPorVenda()).isEqualTo(1);
        assertThat(ultimoNumero()).isEqualTo(1);
    }

    /** Duplo clique de verdade: as duas requisições chegam juntas. */
    @Test
    void duploCliqueSimultaneoGeraUmaVendaSo() throws Exception {
        long parafuso = produto("PAR-1", "10.00", "25.00", 10);
        abrirCaixa(OP1, "100");
        VendaRequest pedido = new VendaRequest(
                List.of(new VendaRequest.Item(parafuso, BigDecimal.ONE, null, null)), null,
                List.of(new VendaRequest.Pagamento(FormaPagamento.PIX, new BigDecimal("25"))));

        int cliques = 4;
        ExecutorService pool = Executors.newFixedThreadPool(cliques);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<VendaService.Resultado>> resultados = new ArrayList<>();
        for (int i = 0; i < cliques; i++) {
            resultados.add(pool.submit(() -> como("op1", Perfil.CAIXA, () -> {
                largada.await();
                return vendaService.finalizar("duplo-clique-1", pedido);
            })));
        }
        largada.countDown();
        int novas = 0;
        for (Future<VendaService.Resultado> f : resultados) {
            VendaService.Resultado r = f.get(30, TimeUnit.SECONDS);
            assertThat(r.venda().numero()).isEqualTo(1);
            if (r.nova()) {
                novas++;
            }
        }
        pool.shutdown();

        assertThat(novas).isEqualTo(1);
        assertSaldo(parafuso, "9");
        assertThat(vendasGravadas()).isEqualTo(1);
    }

    @Test
    void mesmaChaveComOutroConteudoDa409() throws Exception {
        long parafuso = produto("PAR-1", "10.00", "25.00", 10);
        abrirCaixa(OP1, "100");
        abrirCaixa(OP2, "100");
        vender(OP1, "chave-repetida", simples(parafuso, "1", FormaPagamento.PIX, "25"))
                .andExpect(status().isCreated());

        vender(OP1, "chave-repetida", simples(parafuso, "2", FormaPagamento.PIX, "50"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("outro conteúdo")));
        // outro operador com a mesma chave: também não leva a venda alheia
        vender(OP2, "chave-repetida", simples(parafuso, "1", FormaPagamento.PIX, "25"))
                .andExpect(status().isConflict());

        assertSaldo(parafuso, "9");
        assertThat(vendasGravadas()).isEqualTo(1);
    }

    @Test
    void chaveDeIdempotenciaEhObrigatoria() throws Exception {
        long parafuso = produto("PAR-1", "10.00", "25.00", 10);
        abrirCaixa(OP1, "100");

        vender(OP1, null, simples(parafuso, "1", FormaPagamento.PIX, "25")).andExpect(status().isBadRequest());
        vender(OP1, "curta", simples(parafuso, "1", FormaPagamento.PIX, "25"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros['Idempotency-Key']").exists());
        assertThat(vendasGravadas()).isZero();
    }

    // ---------- caixa ----------

    @Test
    void semCaixaAbertoNaoVende() throws Exception {
        long parafuso = produto("PAR-1", "10.00", "25.00", 10);

        vender(OP1, "venda-0001", simples(parafuso, "1", FormaPagamento.PIX, "25"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(containsString("Abra o caixa")));

        long caixa = abrirCaixa(OP1, "100");
        mvc.perform(post("/api/caixas/{id}/fechar", caixa).with(OP1).contentType(MediaType.APPLICATION_JSON)
                .content("{\"contagens\":[{\"forma\":\"DINHEIRO\",\"valorContado\":100}]}")).andExpect(status().isOk());
        vender(OP1, "venda-0002", simples(parafuso, "1", FormaPagamento.PIX, "25"))
                .andExpect(status().isUnprocessableEntity());
        assertSaldo(parafuso, "10");
    }

    /** As vendas entram no esperado do fechamento (dinheiro líquido de troco) e na sangria. */
    @Test
    void fechamentoDoCaixaConfereAsVendasPorFormaDePagamento() throws Exception {
        long parafuso = produto("PAR-1", "10.00", "40.00", 10);
        long caixa = abrirCaixa(OP1, "100");
        vender(OP1, "venda-0001", simples(parafuso, "2", FormaPagamento.DINHEIRO, "100"))   // 80, troco 20
                .andExpect(status().isCreated()).andExpect(jsonPath("$.troco").value(20.00));
        vender(OP1, "venda-0002", simples(parafuso, "1", FormaPagamento.PIX, "40")).andExpect(status().isCreated());

        // dinheiro em caixa: 100 de fundo + 80 de venda
        mvc.perform(post("/api/caixas/{id}/sangria", caixa).with(OP1).contentType(MediaType.APPLICATION_JSON)
                .content("{\"valor\":180.01,\"motivo\":\"Cofre\"}")).andExpect(status().isUnprocessableEntity());
        mvc.perform(post("/api/caixas/{id}/sangria", caixa).with(OP1).contentType(MediaType.APPLICATION_JSON)
                .content("{\"valor\":50,\"motivo\":\"Cofre\"}")).andExpect(status().isOk());

        JsonNode fechado = corpo(mvc.perform(post("/api/caixas/{id}/fechar", caixa).with(OP1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"contagens":[{"forma":"DINHEIRO","valorContado":130},
                                              {"forma":"PIX","valorContado":40}]}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalEsperado").value(170.00))
                .andExpect(jsonPath("$.diferenca").value(0)));
        for (JsonNode c : fechado.get("conferencias")) {
            switch (c.get("forma").asText()) {
                case "DINHEIRO" -> assertThat(c.get("valorEsperado").decimalValue()).isEqualByComparingTo("130");
                case "PIX" -> assertThat(c.get("valorEsperado").decimalValue()).isEqualByComparingTo("40");
                default -> assertThat(c.get("valorEsperado").decimalValue()).isEqualByComparingTo("0");
            }
        }
    }

    // ---------- desconto e preço ----------

    @Test
    void descontoAcimaDoLimiteSoComAdmin() throws Exception {
        long parafuso = produto("PAR-1", "10.00", "25.00", 10);
        abrirCaixa(OP1, "100");
        abrirCaixa(ADMIN, "100");
        // bruto 100: 10,00 é exatamente o limite (10%); 10,01 passa
        String dentro = "{\"itens\":[{\"produtoId\":%d,\"quantidade\":4}],\"desconto\":10,"
                + "\"pagamentos\":[{\"forma\":\"PIX\",\"valor\":90}]}";
        String acima = "{\"itens\":[{\"produtoId\":%d,\"quantidade\":4,\"desconto\":0.01}],\"desconto\":10,"
                + "\"pagamentos\":[{\"forma\":\"PIX\",\"valor\":89.99}]}";

        vender(OP1, "venda-0001", dentro.formatted(parafuso)).andExpect(status().isCreated());
        vender(OP1, "venda-0002", acima.formatted(parafuso))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(containsString("acima do limite de 10% do perfil CAIXA")));
        assertThat(auditoriaDeVendas()).isEmpty();
        assertSaldo(parafuso, "6");

        vender(ADMIN, "venda-0003", acima.formatted(parafuso))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.total").value(89.99));
        assertThat(auditoriaDeVendas()).containsExactly("DESCONTO_ACIMA_LIMITE");
        assertSaldo(parafuso, "2");
    }

    @Test
    void soOAdminAlteraOPreco() throws Exception {
        long parafuso = produto("PAR-1", "10.00", "25.00", 10);
        abrirCaixa(OP1, "100");
        abrirCaixa(ADMIN, "100");
        String comPreco = "{\"itens\":[{\"produtoId\":%d,\"quantidade\":1,\"precoUnitario\":%s}],"
                + "\"pagamentos\":[{\"forma\":\"PIX\",\"valor\":%s}]}";

        vender(OP1, "venda-0001", comPreco.formatted(parafuso, "20", "20"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(containsString("Só o ADMIN altera o preço")));
        // informar o próprio preço de tabela não é alteração
        vender(OP1, "venda-0002", comPreco.formatted(parafuso, "25.00", "25")).andExpect(status().isCreated());
        assertThat(auditoriaDeVendas()).isEmpty();

        vender(ADMIN, "venda-0003", comPreco.formatted(parafuso, "20", "20"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.itens[0].precoTabela").value(25.00))
                .andExpect(jsonPath("$.itens[0].precoUnitario").value(20.00));
        assertThat(auditoriaDeVendas()).containsExactly("PRECO_MANUAL_VENDA");
    }

    // ---------- pedido inválido ----------

    @Test
    void produtoRepetidoOuInexistenteEhRecusado() throws Exception {
        long parafuso = produto("PAR-1", "10.00", "25.00", 10);
        abrirCaixa(OP1, "100");

        vender(OP1, "venda-0001", """
                {"itens":[{"produtoId":%d,"quantidade":1},{"produtoId":%d,"quantidade":1}],
                 "pagamentos":[{"forma":"PIX","valor":50}]}""".formatted(parafuso, parafuso))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.itens").exists());
        vender(OP1, "venda-0002", simples(999_999, "1", FormaPagamento.PIX, "25"))
                .andExpect(status().isNotFound());
        vender(OP1, "venda-0003", "{\"itens\":[],\"pagamentos\":[]}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.itens").exists())
                .andExpect(jsonPath("$.erros.pagamentos").exists());
        assertSaldo(parafuso, "10");
        assertThat(vendasGravadas()).isZero();
    }

    // ---------- consulta ----------

    @Test
    void operadorDeCaixaSoConsultaAsPropriasVendas() throws Exception {
        long parafuso = produto("PAR-1", "10.00", "25.00", 10);
        abrirCaixa(OP1, "100");
        long id = corpo(vender(OP1, "venda-0001", simples(parafuso, "1", FormaPagamento.PIX, "25")))
                .get("id").asLong();

        mvc.perform(get("/api/vendas/{id}", id).with(OP1)).andExpect(status().isOk());
        mvc.perform(get("/api/vendas/{id}", id).with(OP2)).andExpect(status().isNotFound());
        mvc.perform(get("/api/vendas/{id}", id).with(VENDEDOR))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.operador").value("op1"));
    }
}
