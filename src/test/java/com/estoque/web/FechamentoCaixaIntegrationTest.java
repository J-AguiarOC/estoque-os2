package com.estoque.web;

import com.estoque.model.Perfil;
import com.estoque.model.Usuario;
import com.estoque.repository.UsuarioRepository;
import com.estoque.service.IntegrationTestBase;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Critério de pronto da etapa 6 (escopo, fase 4): "o fechamento do caixa confere com a contagem física".
 * <p>
 * Um turno inteiro pela API, com usuários reais: fundo de troco, vendas em todas as formas (com troco e
 * pagamento misto), suprimento, sangria, devolução em dinheiro e cancelamento no débito. No fim, a gaveta
 * é contada nota por nota e os cartões e o PIX pelos extratos; o fechamento tem de dar diferença zero em
 * todas as formas, e o comprovante e os relatórios têm de mostrar os mesmos números.
 */
class FechamentoCaixaIntegrationTest extends IntegrationTestBase {

    private static final String SENHA = "Balcao2026x";
    private static final RequestPostProcessor ADMIN = httpBasic("admin", "admin123");
    private static final RequestPostProcessor OP1 = httpBasic("op1", SENHA);
    private static final RequestPostProcessor OP2 = httpBasic("op2", SENHA);
    private static final RequestPostProcessor VENDEDOR = httpBasic("vendedor1", SENHA);

    @Autowired UsuarioRepository usuarios;
    @Autowired PasswordEncoder encoder;
    @Autowired ObjectMapper json;

    private long parafuso;
    private long bucha;
    private long cabo;
    private long caixa;

    @BeforeEach
    void preparar() {
        String hash = encoder.encode(SENHA);
        usuarios.save(new Usuario("op1", "Operador Um", hash, Perfil.CAIXA));
        usuarios.save(new Usuario("op2", "Operador Dois", hash, Perfil.CAIXA));
        usuarios.save(new Usuario("vendedor1", "Vendedor", hash, Perfil.VENDAS));
        parafuso = produto("PAR-1", "4.00", "10.00", 100);
        bucha = produto("BUC-1", "1.00", "2.50", 100);
        cabo = produto("CAB-1", "3.00", "7.00", 100);
    }

    /**
     * O turno do op1. Na gaveta deve sobrar:
     * 150,00 (fundo) + 30,00 + 10,00 + 25,00 (vendas em dinheiro, sem o troco) + 50,00 (suprimento)
     * − 120,00 (sangria) − 10,00 (devolução) = 135,00.
     */
    private void turno() throws Exception {
        caixa = id(mvc.perform(post("/api/caixas/abrir").with(OP1).contentType(MediaType.APPLICATION_JSON)
                .content("{\"fundoTroco\":150.00}")).andExpect(status().isCreated()));

        // A: 3 parafusos = 30,00; cliente dá 50,00, leva 20,00 de troco
        long a = vender("turno-venda-a", """
                {"itens":[{"produtoId":%d,"quantidade":3}],"pagamentos":[{"forma":"DINHEIRO","valor":50}]}"""
                .formatted(parafuso));
        // B: 2 cabos + 1 bucha = 16,50; 6,50 no PIX e uma nota de 20,00 (troco 10,00)
        vender("turno-venda-b", """
                {"itens":[{"produtoId":%d,"quantidade":2},{"produtoId":%d,"quantidade":1}],
                 "pagamentos":[{"forma":"PIX","valor":6.50},{"forma":"DINHEIRO","valor":20}]}"""
                .formatted(cabo, bucha));
        // C: 1 parafuso no débito (será cancelada)
        long c = vender("turno-venda-c", """
                {"itens":[{"produtoId":%d,"quantidade":1}],"pagamentos":[{"forma":"DEBITO","valor":10}]}"""
                .formatted(parafuso));
        // D: 5 cabos = 35,00 com 3,00 de desconto = 32,00 no crédito
        vender("turno-venda-d", """
                {"itens":[{"produtoId":%d,"quantidade":5}],"desconto":3.00,"pagamentos":[{"forma":"CREDITO","valor":32}]}"""
                .formatted(cabo));
        // E: 10 buchas = 25,00, dinheiro trocado
        vender("turno-venda-e", """
                {"itens":[{"produtoId":%d,"quantidade":10}],"pagamentos":[{"forma":"DINHEIRO","valor":25}]}"""
                .formatted(bucha));

        movimentar("suprimento", "50.00", "Troco do cofre");
        movimentar("sangria", "120.00", "Recolhimento ao cofre");

        // devolução de 1 parafuso da venda A, em dinheiro, saindo desta gaveta
        mvc.perform(post("/api/vendas/{id}/devolucoes", a).with(ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"Sobrou\",\"itens\":[{\"produtoId\":%d,\"quantidade\":1}]}".formatted(parafuso)))
                .andExpect(status().isOk());
        // cancelamento da venda C: estorno no débito
        mvc.perform(post("/api/vendas/{id}/cancelar", c).with(ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"Cartão errado\"}"))
                .andExpect(status().isOk());
    }

    /** O que o operador conta na gaveta, nota por nota e moeda por moeda (valor da cédula → quantidade). */
    private static BigDecimal contarGaveta(Map<String, Integer> cedulas) {
        return cedulas.entrySet().stream()
                .map(e -> new BigDecimal(e.getKey()).multiply(BigDecimal.valueOf(e.getValue())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static Map<String, Integer> gaveta(Object... pares) {
        Map<String, Integer> m = new LinkedHashMap<>();
        for (int i = 0; i < pares.length; i += 2) {
            m.put((String) pares[i], (Integer) pares[i + 1]);
        }
        return m;
    }

    @Test
    @DisplayName("Critério de pronto: o fechamento confere com a contagem física da gaveta e dos extratos")
    void fechamentoConfereComAContagemFisica() throws Exception {
        turno();

        // contagem física: 1 × 100 + 1 × 20 + 1 × 10 + 2 × 2 + 1 moeda de 1 = 135,00
        BigDecimal dinheiro = contarGaveta(gaveta("100", 1, "20", 1, "10", 1, "2", 2, "1", 1));
        assertThat(dinheiro).isEqualByComparingTo("135.00");
        // extratos: PIX 6,50; maquininha débito 10,00 − estorno 10,00 = 0; crédito 32,00
        JsonNode fechado = fechar(dinheiro, "6.50", "0", "32.00", "Conferido com os extratos");

        assertThat(fechado.get("status").asText()).isEqualTo("FECHADO");
        for (JsonNode c : fechado.get("conferencias")) {
            assertThat(c.get("diferenca").decimalValue()).as("diferença em " + c.get("forma"))
                    .isEqualByComparingTo("0");
        }
        assertValor(fechado.get("totalEsperado"), "173.50");
        assertValor(fechado.get("diferenca"), "0");

        // relatório de fechamentos: de onde veio o esperado de cada forma
        JsonNode r = relatorio("caixas", ADMIN);
        assertThat(r.get("linhas").size()).isEqualTo(1);
        JsonNode linha = r.at("/linhas/0");
        assertThat(linha.get("caixaId").asLong()).isEqualTo(caixa);
        assertThat(linha.get("vendas").asLong()).isEqualTo(5);
        assertThat(linha.get("devolucoes").asLong()).isEqualTo(2);
        assertValor(linha.get("fundoTroco"), "150.00");
        assertValor(linha.get("suprimentos"), "50.00");
        assertValor(linha.get("sangrias"), "120.00");
        JsonNode din = linha.at("/formas/0");
        assertThat(din.get("forma").asText()).isEqualTo("DINHEIRO");
        assertValor(din.get("vendas"), "65.00");
        assertValor(din.get("reembolsos"), "10.00");
        assertValor(din.get("esperado"), "135.00");
        assertValor(din.get("contado"), "135.00");
        assertValor(linha.at("/formas/2/vendas"), "10.00");    // débito
        assertValor(linha.at("/formas/2/reembolsos"), "10.00");
        assertValor(linha.at("/formas/2/esperado"), "0");
        assertValor(r.at("/total/diferenca"), "0");

        // o relatório por forma do dia (só o op1) bate com o esperado do caixa, forma a forma
        JsonNode formas = relatorio("formas", ADMIN, "operador", "op1");
        for (int i = 0; i < 4; i++) {
            BigDecimal liquido = formas.at("/linhas/" + i + "/liquido").decimalValue();
            BigDecimal esperado = linha.at("/formas/" + i + "/esperado").decimalValue();
            if (i == 0) { // no dinheiro, o esperado tem ainda fundo, suprimentos e sangrias
                esperado = esperado.subtract(new BigDecimal("150.00")).subtract(new BigDecimal("50.00"))
                        .add(new BigDecimal("120.00"));
            }
            assertThat(liquido).as(formas.at("/linhas/" + i + "/forma").asText()).isEqualByComparingTo(esperado);
        }

        // comprovante de 80 mm para conferir no papel e assinar
        mvc.perform(get("/api/caixas/{id}/comprovante", caixa).with(OP1))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andExpect(header().string("Content-Security-Policy", containsString("default-src 'none'")))
                .andExpect(content().string(containsString("FECHAMENTO DE CAIXA")))
                .andExpect(content().string(containsString("SEM VALOR FISCAL")))
                .andExpect(content().string(containsString("@page { size: 80mm ")))
                .andExpect(content().string(containsString("R$ 135,00")))
                .andExpect(content().string(containsString("R$ 173,50")))
                .andExpect(content().string(containsString("confere")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("falta"))))
                .andExpect(content().string(containsString("Conferido com os extratos")));
    }

    @Test
    void faltaNaGavetaApareceNoComprovanteENoRelatorio() throws Exception {
        turno();
        // faltou uma nota de 5,00: contou 130,00
        fechar(new BigDecimal("130.00"), "6.50", "0", "32.00", null);

        JsonNode r = relatorio("caixas", ADMIN);
        assertValor(r.at("/linhas/0/formas/0/diferenca"), "-5.00");
        assertValor(r.at("/linhas/0/diferenca"), "-5.00");
        assertValor(r.at("/total/formas/0/diferenca"), "-5.00");
        assertValor(r.at("/total/diferenca"), "-5.00");

        mvc.perform(get("/api/caixas/{id}/comprovante", caixa).with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("falta R$ 5,00")));

        String csv = mvc.perform(get("/api/relatorios/vendas/caixas/csv").with(ADMIN))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(csv).contains(";op1;").contains(";Dinheiro;150,00;50,00;120,00;65,00;10,00;135,00;130,00;-5,00\r\n")
                .contains(";Total;;;;Dinheiro;;;;65,00;10,00;135,00;130,00;-5,00\r\n");
    }

    @Test
    void comprovanteDeFechamentoSoDepoisDeFecharESoDeQuemPodeVer() throws Exception {
        turno();
        // fechamento cego: com o caixa aberto, nada de esperado
        mvc.perform(get("/api/caixas/{id}/comprovante", caixa).with(OP1)).andExpect(status().isUnprocessableEntity());

        fechar(new BigDecimal("135.00"), "6.50", "0", "32.00", null);
        mvc.perform(get("/api/caixas/{id}/comprovante", caixa).with(OP2)).andExpect(status().isNotFound());
        mvc.perform(get("/api/caixas/{id}/comprovante", caixa).with(VENDEDOR)).andExpect(status().isOk());

        // o CAIXA só vê os próprios fechamentos no relatório
        assertThat(relatorio("caixas", OP2).get("linhas").size()).isZero();
        assertThat(relatorio("caixas", OP1).get("linhas").size()).isEqualTo(1);
    }

    // ---------- auxiliares ----------

    private JsonNode fechar(BigDecimal dinheiro, String pix, String debito, String credito, String observacao)
            throws Exception {
        String corpo = """
                {"contagens":[{"forma":"DINHEIRO","valorContado":%s},{"forma":"PIX","valorContado":%s},
                 {"forma":"DEBITO","valorContado":%s},{"forma":"CREDITO","valorContado":%s}]%s}"""
                .formatted(dinheiro.toPlainString(), pix, debito, credito,
                        observacao == null ? "" : ",\"observacao\":\"" + observacao + "\"");
        return json.readTree(mvc.perform(post("/api/caixas/{id}/fechar", caixa).with(OP1)
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private long vender(String chave, String corpo) throws Exception {
        return id(mvc.perform(post("/api/vendas").with(OP1).header("Idempotency-Key", chave)
                .contentType(MediaType.APPLICATION_JSON).content(corpo)).andExpect(status().isCreated()));
    }

    private void movimentar(String tipo, String valor, String motivo) throws Exception {
        mvc.perform(post("/api/caixas/{id}/" + tipo, caixa).with(OP1).contentType(MediaType.APPLICATION_JSON)
                .content("{\"valor\":%s,\"motivo\":\"%s\"}".formatted(valor, motivo))).andExpect(status().isOk());
    }

    private JsonNode relatorio(String nome, RequestPostProcessor quem, String... params) throws Exception {
        var req = get("/api/relatorios/vendas/" + nome).with(quem);
        for (int i = 0; i < params.length; i += 2) {
            req.param(params[i], params[i + 1]);
        }
        return json.readTree(mvc.perform(req).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private long id(org.springframework.test.web.servlet.ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString()).get("id").asLong();
    }

    private static void assertValor(JsonNode no, String esperado) {
        assertThat(no.decimalValue()).as(String.valueOf(no)).isEqualByComparingTo(esperado);
    }
}
