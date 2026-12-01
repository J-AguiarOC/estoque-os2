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
import org.junit.jupiter.api.DisplayName;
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
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Cenários de aceite 1 a 7 do escopo do PDV (seção 9), um teste por cenário, pela API e com usuários reais.
 * Serve de evidência para a homologação; as variações de cada regra estão nos testes de cada módulo.
 */
class CenariosAceiteIntegrationTest extends IntegrationTestBase {

    private static final String SENHA = "Balcao2026x";
    private static final RequestPostProcessor ADMIN = httpBasic("admin", "admin123");
    private static final RequestPostProcessor CAIXA1 = httpBasic("caixa1", SENHA);

    @Autowired UsuarioRepository usuarios;
    @Autowired PasswordEncoder encoder;
    @Autowired ObjectMapper json;
    @Autowired VendaService vendaService;

    private String hash;

    @BeforeEach
    void operadores() {
        hash = encoder.encode(SENHA);
        usuarios.save(new Usuario("caixa1", "Operador de caixa 1", hash, Perfil.CAIXA));
        usuarios.save(new Usuario("caixa2", "Operador de caixa 2", hash, Perfil.CAIXA));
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

    private ResultActions vender(RequestPostProcessor quem, String chave, String corpo) throws Exception {
        return mvc.perform(post("/api/vendas").with(quem).header("Idempotency-Key", chave)
                .contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private JsonNode corpo(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private int vendasGravadas() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM vendas", Integer.class);
    }

    private static VendaRequest umItem(long produto) {
        return new VendaRequest(List.of(new VendaRequest.Item(produto, BigDecimal.ONE, null, null)), null,
                List.of(new VendaRequest.Pagamento(FormaPagamento.PIX, new BigDecimal("25"))));
    }

    /** Dispara as tarefas ao mesmo tempo, cada uma logada como o operador indicado. */
    private <T> List<T> simultaneamente(List<String> logins, Callable<T> tarefa) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(logins.size());
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<T>> futuros = new ArrayList<>();
        for (String login : logins) {
            futuros.add(pool.submit(() -> {
                SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken
                        .authenticated(login, null, List.of(new SimpleGrantedAuthority("ROLE_CAIXA"))));
                try {
                    largada.await();
                    return tarefa.call();
                } finally {
                    SecurityContextHolder.clearContext();
                }
            }));
        }
        largada.countDown();
        List<T> resultados = new ArrayList<>();
        for (Future<T> f : futuros) {
            resultados.add(f.get(30, TimeUnit.SECONDS));
        }
        pool.shutdown();
        return resultados;
    }

    // ---------- cenários ----------

    @Test
    @DisplayName("1. Venda com 3 itens e pagamento misto finaliza, baixa o estoque e imprime o comprovante")
    void cenario1() throws Exception {
        long parafuso = produto("PAR-1", "10.00", "25.00", 10);
        long fio = produtoService.criar(new ProdutoRequest("FIO-1", "Fio 2,5mm", null, new BigDecimal("20"),
                new BigDecimal("40.00"), null, UnidadeMedida.KG)).id();
        entrada(fio, "3");
        long bucha = produto("BUC-1", "1.00", "4.00", 5);
        abrirCaixa(CAIXA1, "100");

        // 50 + 50 + 12 = 112; PIX 60 + dinheiro 60 (troco 8)
        JsonNode venda = corpo(vender(CAIXA1, "cenario-1-venda", """
                {"itens":[{"produtoId":%d,"quantidade":2},{"produtoId":%d,"quantidade":1.250},
                          {"produtoId":%d,"quantidade":3}],
                 "pagamentos":[{"forma":"PIX","valor":60},{"forma":"DINHEIRO","valor":60}]}"""
                .formatted(parafuso, fio, bucha))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONCLUIDA"))
                .andExpect(jsonPath("$.total").value(112.00))
                .andExpect(jsonPath("$.troco").value(8.00))
                .andExpect(jsonPath("$.pagamentos.length()").value(2)));

        assertSaldo(parafuso, "8");
        assertSaldo(fio, "1.750");
        assertSaldo(bucha, "2");
        mvc.perform(get("/api/vendas/{id}/comprovante", venda.get("id").asLong()).with(CAIXA1))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andExpect(content().string(containsString("Produto PAR-1")))
                .andExpect(content().string(containsString("Fio 2,5mm")))
                .andExpect(content().string(containsString("Produto BUC-1")))
                .andExpect(content().string(containsString("Pix")))
                .andExpect(content().string(containsString("Dinheiro")))
                .andExpect(content().string(containsString("R$ 112,00")))
                .andExpect(content().string(containsString("Troco")))
                .andExpect(content().string(containsString("não possui valor fiscal")));
    }

    @Test
    @DisplayName("2. Venda acima do estoque é recusada e nada é baixado")
    void cenario2() throws Exception {
        long parafuso = produto("PAR-1", "10.00", "25.00", 10);
        long porca = produto("POR-1", "1.00", "2.00", 1);
        abrirCaixa(CAIXA1, "100");

        vender(CAIXA1, "cenario-2-venda", """
                {"itens":[{"produtoId":%d,"quantidade":2},{"produtoId":%d,"quantidade":5}],
                 "pagamentos":[{"forma":"PIX","valor":60}]}""".formatted(parafuso, porca))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(containsString("Estoque insuficiente")))
                .andExpect(jsonPath("$.detail").value(containsString("POR-1")));

        assertSaldo(parafuso, "10");
        assertSaldo(porca, "1");
        assertThat(vendasGravadas()).isZero();
    }

    @Test
    @DisplayName("3. Duas vendas simultâneas do último item: somente uma conclui")
    void cenario3() throws Exception {
        long ultimo = produto("ULT-1", "10.00", "25.00", 1);
        abrirCaixa(CAIXA1, "100");
        abrirCaixa(httpBasic("caixa2", SENHA), "100");

        List<Boolean> concluiu = simultaneamente(List.of("caixa1", "caixa2"), () -> {
            try {
                vendaService.finalizar("cenario-3-" + SecurityContextHolder.getContext().getAuthentication().getName(),
                        umItem(ultimo));
                return true;
            } catch (RuntimeException e) {
                return false;
            }
        });

        assertThat(concluiu).containsExactlyInAnyOrder(true, false);
        assertSaldo(ultimo, "0");
        assertThat(vendasGravadas()).isEqualTo(1);
    }

    @Test
    @DisplayName("4. Cancelamento pelo ADMIN devolve o estoque e fica registrado no histórico")
    void cenario4() throws Exception {
        long parafuso = produto("PAR-1", "10.00", "25.00", 10);
        abrirCaixa(CAIXA1, "100");
        long id = corpo(vender(CAIXA1, "cenario-4-venda", """
                {"itens":[{"produtoId":%d,"quantidade":4}],"pagamentos":[{"forma":"PIX","valor":100}]}"""
                .formatted(parafuso)).andExpect(status().isCreated())).get("id").asLong();
        assertSaldo(parafuso, "6");

        postJson("/api/vendas/{id}/cancelar", ADMIN, "{\"motivo\":\"Cliente desistiu\"}", id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELADA"));

        assertSaldo(parafuso, "10");
        // histórico do estoque (kardex): a entrada aponta para a venda
        mvc.perform(get("/api/produtos/{id}/movimentacoes", parafuso).with(ADMIN))
                .andExpect(jsonPath("$.content[0].tipo").value("ENTRADA"))
                .andExpect(jsonPath("$.content[0].vendaId").value(id));
        // auditoria: quem cancelou, quando e por quê
        mvc.perform(get("/api/auditoria").param("entidade", "VENDA").param("entidadeId", String.valueOf(id))
                        .with(ADMIN))
                .andExpect(jsonPath("$.content[0].acao").value("CANCELAMENTO_VENDA"))
                .andExpect(jsonPath("$.content[0].usuario").value("admin"))
                .andExpect(jsonPath("$.content[0].dataHora").exists())
                .andExpect(jsonPath("$.content[0].detalhe").value(containsString("Cliente desistiu")));
        // a venda original não foi apagada
        mvc.perform(get("/api/vendas/{id}", id).with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itens[0].quantidade").value(4));
    }

    @Test
    @DisplayName("5. O perfil CAIXA não consegue cancelar venda, alterar preço nem ver o custo")
    void cenario5() throws Exception {
        long parafuso = produto("PAR-1", "10.00", "25.00", 10);
        abrirCaixa(CAIXA1, "100");
        long id = corpo(vender(CAIXA1, "cenario-5-venda", """
                {"itens":[{"produtoId":%d,"quantidade":1}],"pagamentos":[{"forma":"PIX","valor":25}]}"""
                .formatted(parafuso)).andExpect(status().isCreated())).get("id").asLong();

        // cancelar (nem a própria venda) e devolver
        postJson("/api/vendas/{id}/cancelar", CAIXA1, "{\"motivo\":\"Tentativa\"}", id)
                .andExpect(status().isForbidden());
        postJson("/api/vendas/{id}/devolucoes", CAIXA1,
                "{\"motivo\":\"Tentativa\",\"itens\":[{\"produtoId\":%d,\"quantidade\":1}]}".formatted(parafuso), id)
                .andExpect(status().isForbidden());
        // alterar preço: nem na venda, nem no cadastro
        vender(CAIXA1, "cenario-5-preco", """
                {"itens":[{"produtoId":%d,"quantidade":1,"precoUnitario":20}],
                 "pagamentos":[{"forma":"PIX","valor":20}]}""".formatted(parafuso))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(containsString("Só o ADMIN altera o preço")));
        mvc.perform(put("/api/produtos/{id}", parafuso).with(CAIXA1).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"PAR-1\",\"nome\":\"X\",\"precoCusto\":10,\"precoVenda\":20}"))
                .andExpect(status().isForbidden());
        // ver o custo
        mvc.perform(get("/api/produtos/{id}", parafuso).with(CAIXA1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.precoVenda").value(25.00))
                .andExpect(jsonPath("$.precoCusto").doesNotExist());

        mvc.perform(get("/api/vendas/{id}", id).with(CAIXA1)).andExpect(jsonPath("$.status").value("CONCLUIDA"));
        assertSaldo(parafuso, "9");
    }

    @Test
    @DisplayName("6. O fechamento mostra valor esperado, valor contado e diferença")
    void cenario6() throws Exception {
        long parafuso = produto("PAR-1", "10.00", "40.00", 10);
        long caixa = abrirCaixa(CAIXA1, "100");
        vender(CAIXA1, "cenario-6-a", """
                {"itens":[{"produtoId":%d,"quantidade":2}],"pagamentos":[{"forma":"DINHEIRO","valor":100}]}"""
                .formatted(parafuso)).andExpect(status().isCreated()); // 80 em dinheiro, troco 20
        vender(CAIXA1, "cenario-6-b", """
                {"itens":[{"produtoId":%d,"quantidade":1}],"pagamentos":[{"forma":"CREDITO","valor":40}]}"""
                .formatted(parafuso)).andExpect(status().isCreated());

        // dinheiro esperado 180 (100 + 80), contado 175: falta 5; crédito bate
        JsonNode fechado = corpo(postJson("/api/caixas/{id}/fechar", CAIXA1, """
                {"contagens":[{"forma":"DINHEIRO","valorContado":175},{"forma":"CREDITO","valorContado":40}]}""",
                caixa)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalEsperado").value(220.00))
                .andExpect(jsonPath("$.totalContado").value(215.00))
                .andExpect(jsonPath("$.diferenca").value(-5.00)));

        for (JsonNode c : fechado.get("conferencias")) {
            assertThat(c.has("valorEsperado") && c.has("valorContado") && c.has("diferenca")).isTrue();
            if (c.get("forma").asText().equals("DINHEIRO")) {
                assertThat(c.get("valorEsperado").decimalValue()).isEqualByComparingTo("180");
                assertThat(c.get("valorContado").decimalValue()).isEqualByComparingTo("175");
                assertThat(c.get("diferenca").decimalValue()).isEqualByComparingTo("-5");
            }
        }
    }

    @Test
    @DisplayName("7. Duplo clique em Finalizar não gera duas vendas")
    void cenario7() throws Exception {
        long parafuso = produto("PAR-1", "10.00", "25.00", 10);
        abrirCaixa(CAIXA1, "100");

        // dois cliques ao mesmo tempo, com a mesma chave
        List<VendaService.Resultado> cliques = simultaneamente(List.of("caixa1", "caixa1"),
                () -> vendaService.finalizar("cenario-7-clique", umItem(parafuso)));
        // e um reenvio depois (ex.: a resposta se perdeu na rede)
        vender(CAIXA1, "cenario-7-clique", """
                {"itens":[{"produtoId":%d,"quantidade":1}],"pagamentos":[{"forma":"PIX","valor":25}]}"""
                .formatted(parafuso))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.numero").value(1));

        assertThat(cliques).extracting(r -> r.venda().id()).containsOnly(cliques.get(0).venda().id());
        assertThat(cliques).filteredOn(VendaService.Resultado::nova).hasSize(1);
        assertThat(vendasGravadas()).isEqualTo(1);
        assertSaldo(parafuso, "9");
    }
}
