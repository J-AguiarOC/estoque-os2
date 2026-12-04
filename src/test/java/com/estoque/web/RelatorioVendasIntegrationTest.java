package com.estoque.web;

import com.estoque.model.Perfil;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Relatórios de vendas: totais por período e por forma de pagamento, por operador e por produto,
 * cancelamentos e devoluções, CSV e quem vê o quê.
 * <p>
 * Cenário (valores conferidos à mão):
 * <pre>
 * ONTEM  V1 op1  2 × PAR-1 (10,00)              = 20,00  dinheiro 50,00 (troco 30,00)
 *        V2 op1  4 × BUC-1 (2,50) − 1,00 venda  =  9,00  PIX
 * HOJE   V3 op2  PAR-1 + CAB-1 (7,00)           = 17,00  débito 10,00 + dinheiro 10,00 (troco 3,00)
 *        V4 op1  3 × CAB-1                      = 21,00  crédito
 *        devolução de 1 PAR-1 da V1 (de ontem)  = 10,00  em dinheiro
 *        cancelamento da V2 (de ontem)          =  9,00  em PIX
 * </pre>
 * As devoluções contam hoje, dia em que foram feitas, e não no dia da venda.
 */
class RelatorioVendasIntegrationTest extends IntegrationTestBase {

    private static final String SENHA = "Balcao2026x";
    private static final RequestPostProcessor ADMIN = httpBasic("admin", "admin123");
    private static final RequestPostProcessor OP1 = httpBasic("op1", SENHA);
    private static final RequestPostProcessor OP2 = httpBasic("op2", SENHA);
    private static final RequestPostProcessor VENDEDOR = httpBasic("vendedor1", SENHA);
    private static final RequestPostProcessor ESTOQUISTA = httpBasic("estoque1", SENHA);

    private static final String HOJE = LocalDate.now().toString();
    private static final String ONTEM = LocalDate.now().minusDays(1).toString();

    @Autowired UsuarioRepository usuarios;
    @Autowired PasswordEncoder encoder;
    @Autowired ObjectMapper json;

    private long parafuso;
    private long bucha;
    private long cabo;

    @BeforeEach
    void preparar() throws Exception {
        String hash = encoder.encode(SENHA);
        usuarios.save(new Usuario("op1", "Operador Um", hash, Perfil.CAIXA));
        usuarios.save(new Usuario("op2", "Operador Dois", hash, Perfil.CAIXA));
        usuarios.save(new Usuario("vendedor1", "Vendedor", hash, Perfil.VENDAS));
        usuarios.save(new Usuario("estoque1", "Estoquista", hash, Perfil.ESTOQUE));
        parafuso = produto("PAR-1", "4.00", "10.00", 50);
        bucha = produto("BUC-1", "1.00", "2.50", 50);
        cabo = produto("CAB-1", "3.00", "7.00", 50);
        abrirCaixa(OP1);
        abrirCaixa(OP2);

        long v1 = vender(OP1, "v1-chave-ontem", """
                {"itens":[{"produtoId":%d,"quantidade":2}],"pagamentos":[{"forma":"DINHEIRO","valor":50}]}"""
                .formatted(parafuso));
        long v2 = vender(OP1, "v2-chave-ontem", """
                {"itens":[{"produtoId":%d,"quantidade":4}],"desconto":1.00,"pagamentos":[{"forma":"PIX","valor":9}]}"""
                .formatted(bucha));
        vender(OP2, "v3-chave-hoje", """
                {"itens":[{"produtoId":%d,"quantidade":1},{"produtoId":%d,"quantidade":1}],
                 "pagamentos":[{"forma":"DEBITO","valor":10},{"forma":"DINHEIRO","valor":10}]}"""
                .formatted(parafuso, cabo));
        vender(OP1, "v4-chave-hoje", """
                {"itens":[{"produtoId":%d,"quantidade":3}],"pagamentos":[{"forma":"CREDITO","valor":21}]}"""
                .formatted(cabo));
        LocalDateTime ontem = LocalDateTime.now().minusDays(1);
        jdbc.update("UPDATE vendas SET data_hora = ? WHERE id IN (?, ?)", ontem, v1, v2);

        mvc.perform(post("/api/vendas/{id}/devolucoes", v1).with(ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"Peça errada\",\"itens\":[{\"produtoId\":%d,\"quantidade\":1}]}"
                                .formatted(parafuso)))
                .andExpect(status().isOk());
        mvc.perform(post("/api/vendas/{id}/cancelar", v2).with(ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"Cliente desistiu\"}"))
                .andExpect(status().isOk());
    }

    private void abrirCaixa(RequestPostProcessor quem) throws Exception {
        mvc.perform(post("/api/caixas/abrir").with(quem).contentType(MediaType.APPLICATION_JSON)
                .content("{\"fundoTroco\":100}")).andExpect(status().isCreated());
    }

    private long vender(RequestPostProcessor quem, String chave, String corpo) throws Exception {
        String resposta = mvc.perform(post("/api/vendas").with(quem).header("Idempotency-Key", chave)
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(resposta).get("id").asLong();
    }

    private JsonNode relatorio(String nome, RequestPostProcessor quem, String... params) throws Exception {
        var req = get("/api/relatorios/vendas/" + nome).with(quem);
        for (int i = 0; i < params.length; i += 2) {
            req.param(params[i], params[i + 1]);
        }
        return json.readTree(mvc.perform(req).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private static void assertValor(JsonNode no, String esperado) {
        assertThat(no.decimalValue()).as(no.toString()).isEqualByComparingTo(esperado);
    }

    // ---------- por período ----------

    @Test
    void totaisPorDiaComDevolucoesNoDiaEmQueForamFeitas() throws Exception {
        JsonNode r = relatorio("periodo", ADMIN, "de", ONTEM, "ate", HOJE);
        assertThat(r.get("de").asText()).isEqualTo(ONTEM);
        assertThat(r.get("operador").isNull()).isTrue();
        assertThat(r.at("/linhas").size()).isEqualTo(2);

        JsonNode ontem = r.at("/linhas/0");
        assertThat(ontem.get("dia").asText()).isEqualTo(ONTEM);
        assertThat(ontem.get("vendas").asLong()).isEqualTo(2);
        assertValor(ontem.get("bruto"), "30.00");
        assertValor(ontem.get("descontos"), "1.00");
        assertValor(ontem.get("vendido"), "29.00");
        assertThat(ontem.get("devolucoes").asLong()).isZero();
        assertValor(ontem.get("liquido"), "29.00");
        assertValor(ontem.get("ticketMedio"), "20.00"); // a venda cancelada (9,00) fica fora (#50)

        JsonNode hoje = r.at("/linhas/1");
        assertThat(hoje.get("dia").asText()).isEqualTo(HOJE);
        assertValor(hoje.get("vendido"), "38.00");
        assertThat(hoje.get("devolucoes").asLong()).isEqualTo(2);
        assertValor(hoje.get("devolvido"), "19.00"); // as devoluções das vendas de ontem caem hoje
        assertValor(hoje.get("liquido"), "19.00");

        JsonNode total = r.get("total");
        assertThat(total.get("dia").isNull()).isTrue();
        assertThat(total.get("vendas").asLong()).isEqualTo(4);
        assertValor(total.get("bruto"), "68.00");
        assertValor(total.get("vendido"), "67.00");
        assertValor(total.get("devolvido"), "19.00");
        assertValor(total.get("liquido"), "48.00");
        assertValor(total.get("ticketMedio"), "19.33"); // (67 − 9) / 3
    }

    @Test
    void periodoDeUmDiaSoContaOQueAconteceuNele() throws Exception {
        JsonNode ontem = relatorio("periodo", ADMIN, "de", ONTEM, "ate", ONTEM).get("total");
        assertValor(ontem.get("vendido"), "29.00");
        assertValor(ontem.get("devolvido"), "0");

        // sem datas = hoje
        JsonNode hoje = relatorio("periodo", ADMIN);
        assertThat(hoje.get("de").asText()).isEqualTo(HOJE);
        assertThat(hoje.get("ate").asText()).isEqualTo(HOJE);
        assertValor(hoje.at("/total/vendido"), "38.00");
        assertValor(hoje.at("/total/liquido"), "19.00");

        JsonNode semMovimento = relatorio("periodo", ADMIN, "de", "2020-01-01", "ate", "2020-01-31");
        assertThat(semMovimento.get("linhas").size()).isZero();
        assertValor(semMovimento.at("/total/vendido"), "0");
        assertValor(semMovimento.at("/total/ticketMedio"), "0");
    }

    @Test
    void periodoInvertidoDa400() throws Exception {
        for (String nome : new String[]{"periodo", "formas", "operadores", "produtos", "devolucoes", "caixas"}) {
            mvc.perform(get("/api/relatorios/vendas/" + nome).with(ADMIN).param("de", HOJE).param("ate", ONTEM))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.erros.de").exists());
        }
    }

    // ---------- por forma de pagamento ----------

    @Test
    void totaisPorFormaDePagamentoSemOTroco() throws Exception {
        JsonNode r = relatorio("formas", ADMIN, "de", ONTEM, "ate", HOJE);
        assertThat(r.get("linhas").findValuesAsText("forma")).containsExactly("DINHEIRO", "PIX", "DEBITO", "CREDITO");

        JsonNode dinheiro = r.at("/linhas/0");
        assertThat(dinheiro.get("vendas").asLong()).isEqualTo(2);
        assertValor(dinheiro.get("recebido"), "27.00"); // 20,00 da V1 + 7,00 da V3: o troco não entra
        assertThat(dinheiro.get("devolucoes").asLong()).isEqualTo(1);
        assertValor(dinheiro.get("reembolsado"), "10.00");
        assertValor(dinheiro.get("liquido"), "17.00");

        JsonNode pix = r.at("/linhas/1");
        assertValor(pix.get("recebido"), "9.00");
        assertValor(pix.get("reembolsado"), "9.00");
        assertValor(pix.get("liquido"), "0");
        assertValor(r.at("/linhas/2/recebido"), "10.00");
        assertValor(r.at("/linhas/3/recebido"), "21.00");

        JsonNode total = r.get("total");
        assertThat(total.get("vendas").asLong()).isEqualTo(4); // a V3 (mista) conta uma vez
        assertThat(total.get("devolucoes").asLong()).isEqualTo(2);
        assertValor(total.get("recebido"), "67.00");
        assertValor(total.get("reembolsado"), "19.00");
        assertValor(total.get("liquido"), "48.00");
    }

    @Test
    void formasPorDiaEPorOperador() throws Exception {
        JsonNode ontem = relatorio("formas", ADMIN, "de", ONTEM, "ate", ONTEM);
        assertValor(ontem.at("/linhas/0/recebido"), "20.00");
        assertValor(ontem.at("/linhas/0/reembolsado"), "0");
        assertValor(ontem.at("/linhas/1/recebido"), "9.00");
        assertValor(ontem.at("/total/liquido"), "29.00");

        JsonNode op2 = relatorio("formas", VENDEDOR, "de", ONTEM, "ate", HOJE, "operador", "op2");
        assertThat(op2.get("operador").asText()).isEqualTo("op2");
        assertValor(op2.at("/linhas/0/recebido"), "7.00");
        assertValor(op2.at("/linhas/2/recebido"), "10.00");
        assertValor(op2.at("/total/liquido"), "17.00");
    }

    /** O mesmo líquido por qualquer caminho: forma, dia, operador e produto. */
    @Test
    void todosOsRelatoriosFechamEntreSi() throws Exception {
        String[] periodo = {"de", ONTEM, "ate", HOJE};
        BigDecimal porForma = relatorio("formas", ADMIN, periodo).at("/total/liquido").decimalValue();
        BigDecimal porDia = relatorio("periodo", ADMIN, periodo).at("/total/liquido").decimalValue();
        BigDecimal porOperador = relatorio("operadores", ADMIN, periodo).at("/total/liquido").decimalValue();
        BigDecimal porProduto = relatorio("produtos", ADMIN, periodo).at("/total/valorLiquido").decimalValue();
        BigDecimal devolvido = relatorio("devolucoes", ADMIN, periodo).at("/total/valor").decimalValue();

        assertThat(porForma).isEqualByComparingTo("48.00");
        assertThat(porDia).isEqualByComparingTo(porForma);
        assertThat(porOperador).isEqualByComparingTo(porForma);
        assertThat(porProduto).isEqualByComparingTo(porForma);
        assertThat(devolvido).isEqualByComparingTo("19.00");
    }

    // ---------- por operador e por produto ----------

    @Test
    void porOperadorComAsDevolucoesNoOperadorDaVenda() throws Exception {
        JsonNode r = relatorio("operadores", ADMIN, "de", ONTEM, "ate", HOJE);
        assertThat(r.get("linhas").findValuesAsText("operador")).containsExactly("op1", "op2");
        JsonNode op1 = r.at("/linhas/0");
        assertThat(op1.get("nome").asText()).isEqualTo("Operador Um");
        assertThat(op1.get("vendas").asLong()).isEqualTo(3);
        assertValor(op1.get("vendido"), "50.00");
        assertThat(op1.get("devolucoes").asLong()).isEqualTo(2);
        assertValor(op1.get("devolvido"), "19.00");
        assertValor(op1.get("liquido"), "31.00");
        assertValor(op1.get("ticketMedio"), "20.50"); // (50 − 9) / 2
        assertValor(r.at("/linhas/1/liquido"), "17.00");
        assertThat(r.at("/total/vendas").asLong()).isEqualTo(4);
    }

    @Test
    void maisVendidosPeloValorLiquido() throws Exception {
        JsonNode r = relatorio("produtos", ADMIN, "de", ONTEM, "ate", HOJE);
        assertThat(r.get("linhas").findValuesAsText("sku")).containsExactly("CAB-1", "PAR-1", "BUC-1");

        JsonNode par = r.at("/linhas/1");
        assertThat(par.get("nome").asText()).isEqualTo("Produto PAR-1");
        assertThat(par.get("unidade").asText()).isEqualTo("UN");
        assertValor(par.get("quantidadeVendida"), "3");
        assertValor(par.get("valorVendido"), "30.00");
        assertValor(par.get("quantidadeDevolvida"), "1");
        assertValor(par.get("valorDevolvido"), "10.00");
        assertValor(par.get("quantidadeLiquida"), "2");
        assertValor(par.get("valorLiquido"), "20.00");

        JsonNode buc = r.at("/linhas/2");
        assertValor(buc.get("valorVendido"), "9.00"); // 10,00 menos o desconto de 1,00 da venda
        assertValor(buc.get("valorLiquido"), "0");

        assertThat(r.at("/total/quantidadeVendida").isNull()).isTrue(); // unidades não se somam
        assertValor(r.at("/total/valorVendido"), "67.00");
    }

    // ---------- cancelamentos e devoluções ----------

    @Test
    void cancelamentosEDevolucoesComQuemFezEReembolso() throws Exception {
        JsonNode r = relatorio("devolucoes", ADMIN, "de", HOJE, "ate", HOJE);
        assertThat(r.get("linhas").size()).isEqualTo(2);

        JsonNode dev = r.at("/linhas/0");
        assertThat(dev.get("tipo").asText()).isEqualTo("DEVOLUCAO");
        assertThat(dev.get("vendaNumero").asLong()).isEqualTo(1);
        assertThat(dev.get("operador").asText()).isEqualTo("op1");
        assertThat(dev.get("usuario").asText()).isEqualTo("admin");
        assertThat(dev.get("motivo").asText()).isEqualTo("Peça errada");
        assertValor(dev.get("valor"), "10.00");
        assertThat(dev.at("/itens/0/sku").asText()).isEqualTo("PAR-1");
        assertValor(dev.at("/itens/0/quantidade"), "1");
        assertThat(dev.at("/reembolsos/0/forma").asText()).isEqualTo("DINHEIRO");

        JsonNode canc = r.at("/linhas/1");
        assertThat(canc.get("tipo").asText()).isEqualTo("CANCELAMENTO");
        assertThat(canc.at("/reembolsos/0/forma").asText()).isEqualTo("PIX");
        assertValor(canc.at("/reembolsos/0/valor"), "9.00");

        JsonNode total = r.get("total");
        assertThat(total.get("cancelamentos").asLong()).isEqualTo(1);
        assertThat(total.get("devolucoes").asLong()).isEqualTo(1);
        assertValor(total.get("valor"), "19.00");
        assertThat(total.get("porForma").size()).isEqualTo(2);

        // ontem não houve devolução (as vendas de ontem foram devolvidas hoje)
        assertThat(relatorio("devolucoes", ADMIN, "de", ONTEM, "ate", ONTEM).get("linhas").size()).isZero();
        assertThat(relatorio("devolucoes", ADMIN, "de", HOJE, "ate", HOJE, "operador", "op2").get("linhas").size()).isZero();
    }

    // ---------- Curva ABC (relatório de estoque) ----------

    /**
     * Pendência da etapa 4: item vendido e devolvido não é consumo. A bucha foi vendida e cancelada (sai da
     * curva); do parafuso, 3 saíram e 1 voltou.
     */
    @Test
    void curvaAbcDescontaAsDevolucoesDeVenda() throws Exception {
        JsonNode r = json.readTree(mvc.perform(get("/api/relatorios/curva-abc").with(ADMIN)
                        .param("inicio", ONTEM).param("fim", HOJE))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(r.get("itens").findValuesAsText("sku")).containsExactly("CAB-1", "PAR-1");
        assertValor(r.at("/itens/0/valor"), "28.00");
        assertValor(r.at("/itens/1/valor"), "20.00");
        assertValor(r.get("total"), "48.00");
    }

    // ---------- CSV ----------

    @Test
    void csvDeCadaRelatorioComLinhaDeTotal() throws Exception {
        String csv = mvc.perform(get("/api/relatorios/vendas/formas/csv").with(ADMIN).param("de", ONTEM).param("ate", HOJE))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string("Content-Disposition",
                        containsString("vendas-por-forma_%s_%s.csv".formatted(ONTEM, HOJE))))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(csv).startsWith("﻿Forma;Vendas;Recebido;Devoluções;Reembolsado;Líquido\r\n")
                .contains("Dinheiro;2;27,00;1;10,00;17,00\r\n")
                .endsWith("Total;4;67,00;2;19,00;48,00\r\n");

        String dias = csvDe("periodo");
        assertThat(dias).contains(LocalDate.now().minusDays(1).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")) + ";2;30,00;1,00;29,00;0;0,00;29,00;20,00")
                .endsWith("Total;4;68,00;1,00;67,00;2;19,00;48,00;19,33\r\n");
        assertThat(csvDe("operadores")).contains("op1;Operador Um;3;50,00;2;19,00;31,00;20,50");
        assertThat(csvDe("produtos")).contains("1;CAB-1;Produto CAB-1;UN;4,000;28,00;0,000;0,00;4,000;28,00")
                .endsWith(";Total;;;;67,00;;19,00;;48,00\r\n");
        assertThat(csvDe("devolucoes")).contains("Devolução;1;op1;admin;Peça errada;")
                .contains("PAR-1 1,000 UN;10,00;10,00;0,00;0,00;0,00")
                .endsWith("Total;;;;;;;;19,00;10,00;9,00;0,00;0,00\r\n");
        assertThat(csvDe("caixas")).startsWith("﻿Caixa;Operador;Abertura;Fechamento");
    }

    private String csvDe(String nome) throws Exception {
        return mvc.perform(get("/api/relatorios/vendas/" + nome + "/csv").with(ADMIN).param("de", ONTEM).param("ate", HOJE))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    // ---------- quem vê o quê ----------

    @Test
    void caixaVeSoOsPropriosDadosMesmoPedindoOutroOperador() throws Exception {
        JsonNode r = relatorio("periodo", OP2, "de", ONTEM, "ate", HOJE, "operador", "op1");
        assertThat(r.get("operador").asText()).isEqualTo("op2");
        assertValor(r.at("/total/vendido"), "17.00");
        assertValor(r.at("/total/devolvido"), "0");

        assertThat(relatorio("operadores", OP2, "de", ONTEM, "ate", HOJE).get("linhas").findValuesAsText("operador"))
                .containsExactly("op2");
        assertThat(relatorio("devolucoes", OP2, "de", ONTEM, "ate", HOJE).get("linhas").size()).isZero();
        mvc.perform(get("/api/relatorios/vendas/produtos/csv").with(OP2).param("de", ONTEM).param("ate", HOJE))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("PAR-1")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("BUC-1"))));
    }

    @Test
    void vendasVeTodosEEstoqueNaoAcessa() throws Exception {
        mvc.perform(get("/api/relatorios/vendas/operadores").with(VENDEDOR).param("de", ONTEM).param("ate", HOJE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.linhas[*].operador", contains("op1", "op2")));
        for (String rota : new String[]{"periodo", "formas", "operadores", "produtos", "devolucoes", "caixas",
                "formas/csv"}) {
            mvc.perform(get("/api/relatorios/vendas/" + rota).with(ESTOQUISTA)).andExpect(status().isForbidden());
        }
    }

    // ---------- revisão da auditoria (#46, #47, #48) ----------

    private long caixaAberto(String login) {
        return jdbc.queryForObject("SELECT c.id FROM caixas c JOIN usuarios u ON u.id = c.operador_id "
                + "WHERE u.login = ? AND c.status = 'ABERTO'", Long.class, login);
    }

    private void fechar(RequestPostProcessor quem, long caixa) throws Exception {
        mvc.perform(post("/api/caixas/{id}/fechar", caixa).with(quem).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"contagens\":[{\"forma\":\"DINHEIRO\",\"valorContado\":0}]}"))
                .andExpect(status().isOk());
    }

    /** #46: o líquido por forma do relatório bate com vendas − reembolsos dos fechamentos dos caixas. */
    @Test
    void relatorioPorFormaConciliaComOFechamentoDosCaixas() throws Exception {
        fechar(OP1, caixaAberto("op1"));
        fechar(OP2, caixaAberto("op2"));
        JsonNode formas = relatorio("formas", ADMIN, "de", ONTEM, "ate", HOJE).get("linhas");
        JsonNode caixas = relatorio("caixas", ADMIN, "de", HOJE, "ate", HOJE).at("/total/formas");
        assertThat(formas).hasSize(4);
        for (JsonNode linha : formas) {
            String forma = linha.get("forma").asText();
            JsonNode doCaixa = null;
            for (JsonNode f : caixas) {
                if (f.get("forma").asText().equals(forma)) {
                    doCaixa = f;
                }
            }
            assertThat(doCaixa).as(forma).isNotNull();
            assertThat(linha.get("liquido").decimalValue()).as(forma)
                    .isEqualByComparingTo(doCaixa.get("vendas").decimalValue().subtract(doCaixa.get("reembolsos").decimalValue()));
        }
    }

    /** #47: com filtro de operador, o reembolso conta para quem o pagou do próprio caixa, como no fechamento. */
    @Test
    void reembolsoPorFormaContaParaOCaixaDeOndeSaiu() throws Exception {
        long v4 = jdbc.queryForObject("SELECT id FROM vendas WHERE chave_idempotencia = 'v4-chave-hoje'", Long.class);
        fechar(OP1, caixaAberto("op1"));
        abrirCaixa(ADMIN);
        mvc.perform(post("/api/vendas/{id}/devolucoes", v4).with(ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"Defeito\",\"itens\":[{\"produtoId\":%d,\"quantidade\":1}]}".formatted(cabo)))
                .andExpect(status().isOk());

        JsonNode op1 = relatorio("formas", ADMIN, "de", HOJE, "ate", HOJE, "operador", "op1");
        JsonNode admin = relatorio("formas", ADMIN, "de", HOJE, "ate", HOJE, "operador", "admin");
        // os 19,00 do cenário saíram do caixa do op1 (ainda aberto); os 7,00 de agora, do caixa do admin
        assertValor(op1.at("/total/reembolsado"), "19.00");
        assertValor(admin.at("/linhas/3/reembolsado"), "7.00"); // CREDITO, do caixa do admin
        assertThat(admin.at("/linhas/3/forma").asText()).isEqualTo("CREDITO");
        assertThat(admin.at("/total/devolucoes").asLong()).isEqualTo(1);
    }

    /** #48: período sem limite ou com data absurda dá 400, não 500 nem uma consulta da tabela inteira. */
    @Test
    void periodoLongoOuAbsurdoDa400() throws Exception {
        mvc.perform(get("/api/relatorios/vendas/periodo").with(ADMIN).param("de", "2026-01-01")
                        .param("ate", "+999999999-12-31"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/relatorios/vendas/produtos").with(ADMIN).param("de", "2024-01-01")
                        .param("ate", "2026-01-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.de").value(containsString("366")));
    }
}

