package com.estoque.web;

import com.estoque.dto.AbrirCaixaRequest;
import com.estoque.dto.MovimentoCaixaRequest;
import com.estoque.exception.BusinessException;
import com.estoque.model.Perfil;
import com.estoque.model.Usuario;
import com.estoque.repository.UsuarioRepository;
import com.estoque.service.CaixaService;
import com.estoque.service.IntegrationTestBase;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Caixa pela API, com usuários reais (httpBasic): abertura, sangria, suprimento, fechamento e posse. */
class CaixaIntegrationTest extends IntegrationTestBase {

    private static final String SENHA = "Balcao2026x";
    private static final RequestPostProcessor ADMIN = httpBasic("admin", "admin123");
    private static final RequestPostProcessor OP1 = httpBasic("op1", SENHA);
    private static final RequestPostProcessor OP2 = httpBasic("op2", SENHA);
    private static final RequestPostProcessor VENDEDOR = httpBasic("vendedor1", SENHA);

    @Autowired UsuarioRepository usuarios;
    @Autowired PasswordEncoder encoder;
    @Autowired ObjectMapper json;
    @Autowired CaixaService caixaService;

    @BeforeEach
    void usuarios() {
        String hash = encoder.encode(SENHA);
        usuarios.save(new Usuario("op1", "Operador 1", hash, Perfil.CAIXA));
        usuarios.save(new Usuario("op2", "Operador 2", hash, Perfil.CAIXA));
        usuarios.save(new Usuario("vendedor1", "Vendedor", hash, Perfil.VENDAS));
    }

    // ---------- helpers ----------

    private ResultActions postJson(String url, RequestPostProcessor quem, String corpo, Object... vars)
            throws Exception {
        return mvc.perform(post(url, vars).with(quem).contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private long abrir(RequestPostProcessor quem, String fundo) throws Exception {
        String corpo = postJson("/api/caixas/abrir", quem, "{\"fundoTroco\":" + fundo + "}")
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(corpo).get("id").asLong();
    }

    private ResultActions sangria(long caixa, RequestPostProcessor quem, String valor) throws Exception {
        return postJson("/api/caixas/{id}/sangria", quem,
                "{\"valor\":%s,\"motivo\":\"Recolhimento ao cofre\"}".formatted(valor), caixa);
    }

    private ResultActions suprimento(long caixa, RequestPostProcessor quem, String valor) throws Exception {
        return postJson("/api/caixas/{id}/suprimento", quem,
                "{\"valor\":%s,\"motivo\":\"Reforço de troco\"}".formatted(valor), caixa);
    }

    private ResultActions fechar(long caixa, RequestPostProcessor quem, String contagens) throws Exception {
        return postJson("/api/caixas/{id}/fechar", quem, "{\"contagens\":" + contagens + "}", caixa);
    }

    private static final String SO_DINHEIRO_100 = "[{\"forma\":\"DINHEIRO\",\"valorContado\":100}]";

    private int caixasAbertos() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM caixas WHERE status = 'ABERTO'", Integer.class);
    }

    private JsonNode conferencia(JsonNode caixa, String forma) {
        for (JsonNode c : caixa.get("conferencias")) {
            if (c.get("forma").asText().equals(forma)) {
                return c;
            }
        }
        throw new AssertionError("Sem conferência de " + forma);
    }

    // ---------- abertura e "um caixa aberto por operador" ----------

    @Test
    void abreCaixaComFundoDeTroco() throws Exception {
        postJson("/api/caixas/abrir", OP1, "{\"fundoTroco\":150.00}")
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", matchesPattern(".*/api/caixas/\\d+$")))
                .andExpect(jsonPath("$.operador").value("op1"))
                .andExpect(jsonPath("$.status").value("ABERTO"))
                .andExpect(jsonPath("$.fundoTroco").value(150.00))
                .andExpect(jsonPath("$.movimentos").isEmpty())
                // fechamento cego: nada de esperado antes de fechar
                .andExpect(jsonPath("$.totalEsperado").doesNotExist());
    }

    @Test
    void fundoDeTrocoAusenteOuNegativoDa400() throws Exception {
        postJson("/api/caixas/abrir", OP1, "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.fundoTroco").exists());
        postJson("/api/caixas/abrir", OP1, "{\"fundoTroco\":-1}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.fundoTroco").exists());
        assertThat(caixasAbertos()).isZero();
    }

    @Test
    void operadorNaoAbreDoisCaixas() throws Exception {
        long primeiro = abrir(OP1, "100");

        postJson("/api/caixas/abrir", OP1, "{\"fundoTroco\":50}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("caixa " + primeiro)));

        assertThat(caixasAbertos()).isEqualTo(1);
    }

    @Test
    void cadaOperadorTemOSeuCaixaAberto() throws Exception {
        abrir(OP1, "100");
        abrir(OP2, "80");
        abrir(ADMIN, "0");

        assertThat(caixasAbertos()).isEqualTo(3);
    }

    @Test
    void depoisDeFecharOOperadorAbreOutroCaixa() throws Exception {
        long primeiro = abrir(OP1, "100");
        fechar(primeiro, OP1, SO_DINHEIRO_100).andExpect(status().isOk());

        long segundo = abrir(OP1, "120");

        assertThat(segundo).isNotEqualTo(primeiro);
        assertThat(caixasAbertos()).isEqualTo(1);
    }

    /** Rede de segurança: mesmo que a aplicação falhe, o banco recusa o segundo caixa aberto. */
    @Test
    void bancoRecusaSegundoCaixaAbertoDoMesmoOperador() throws Exception {
        abrir(OP1, "100");
        Long op1 = usuarios.findByLogin("op1").orElseThrow().getId();

        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO caixas (operador_id, operador_aberto_id, status, fundo_troco, data_abertura)
                VALUES (?, ?, 'ABERTO', 0, CURRENT_TIMESTAMP)""", op1, op1))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    /** Vários cliques/abas abrindo ao mesmo tempo: só um caixa aberto no fim. */
    @Test
    void aberturasSimultaneasDoMesmoOperadorGeramUmSoCaixa() throws Exception {
        int tentativas = 8;
        ExecutorService pool = Executors.newFixedThreadPool(tentativas);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Boolean>> resultados = new ArrayList<>();
        for (int i = 0; i < tentativas; i++) {
            resultados.add(pool.submit(() -> {
                SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken
                        .authenticated("op1", null, List.of(new SimpleGrantedAuthority("ROLE_CAIXA"))));
                try {
                    largada.await();
                    caixaService.abrir(new AbrirCaixaRequest(new BigDecimal("100")));
                    return true;
                } catch (RuntimeException e) {
                    return false;
                } finally {
                    SecurityContextHolder.clearContext();
                }
            }));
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
        assertThat(caixasAbertos()).isEqualTo(1);
    }

    // ---------- sangria e suprimento ----------

    @Test
    void sangriaESuprimentoFicamRegistradosComMotivoEQuemFez() throws Exception {
        long caixa = abrir(OP1, "100");

        suprimento(caixa, OP1, "50").andExpect(status().isOk());
        sangria(caixa, OP1, "30.25")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.movimentos.length()").value(2))
                .andExpect(jsonPath("$.movimentos[0].tipo").value("SUPRIMENTO"))
                .andExpect(jsonPath("$.movimentos[0].valor").value(50.00))
                .andExpect(jsonPath("$.movimentos[0].motivo").value("Reforço de troco"))
                .andExpect(jsonPath("$.movimentos[1].tipo").value("SANGRIA"))
                .andExpect(jsonPath("$.movimentos[1].valor").value(30.25))
                .andExpect(jsonPath("$.movimentos[1].usuario").value("op1"))
                .andExpect(jsonPath("$.movimentos[1].id").isNumber());
    }

    @Test
    void sangriaESuprimentoExigemMotivoEValorPositivo() throws Exception {
        long caixa = abrir(OP1, "100");

        postJson("/api/caixas/{id}/sangria", OP1, "{\"valor\":10,\"motivo\":\"  \"}", caixa)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.motivo").exists());
        postJson("/api/caixas/{id}/suprimento", OP1, "{\"valor\":10}", caixa)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.motivo").exists());
        postJson("/api/caixas/{id}/suprimento", OP1, "{\"valor\":0,\"motivo\":\"Troco\"}", caixa)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.valor").exists());
        postJson("/api/caixas/{id}/sangria", OP1, "{\"valor\":1.001,\"motivo\":\"Cofre\"}", caixa)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.valor").exists());

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM movimentos_caixa", Integer.class)).isZero();
    }

    @Test
    void sangriaAcimaDoDinheiroEmCaixaDa422ENadaEhGravado() throws Exception {
        long caixa = abrir(OP1, "100");
        suprimento(caixa, OP1, "20").andExpect(status().isOk());

        sangria(caixa, OP1, "120.01")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(containsString("dinheiro em caixa")))
                // sem valores na mensagem (#62): nada de ajudar a reconstruir o esperado antes do fechamento
                .andExpect(jsonPath("$.detail").value(matchesPattern("\\D*")));

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM movimentos_caixa WHERE tipo = 'SANGRIA'",
                Integer.class)).isZero();
        sangria(caixa, OP1, "120").andExpect(status().isOk()); // tudo o que há: permitido
    }

    /** #61: duas sangrias ao mesmo tempo que juntas passam do dinheiro: a trava do caixa deixa passar uma. */
    @Test
    void sangriasSimultaneasNaoPassamDoDinheiroEmCaixa() throws Exception {
        long caixa = abrir(OP1, "100");
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Object>> resultados = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            resultados.add(pool.submit(() -> {
                SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken
                        .authenticated("op1", null, List.of(new SimpleGrantedAuthority("ROLE_CAIXA"))));
                try {
                    largada.await();
                    caixaService.sangria(caixa, new MovimentoCaixaRequest(new BigDecimal("60"), "Cofre"));
                    return "ok";
                } catch (RuntimeException e) {
                    return e;
                } finally {
                    SecurityContextHolder.clearContext();
                }
            }));
        }
        largada.countDown();
        List<Object> fim = new ArrayList<>();
        for (Future<Object> f : resultados) {
            fim.add(f.get(30, TimeUnit.SECONDS));
        }
        pool.shutdown();

        assertThat(fim).containsOnlyOnce("ok");
        // quem chegou depois esperou a trava e viu a primeira sangria: regra de negócio, não conflito de versão
        assertThat(fim).filteredOn(r -> r != "ok").singleElement().isInstanceOf(BusinessException.class);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM movimentos_caixa WHERE tipo = 'SANGRIA'",
                Integer.class)).isEqualTo(1);
    }

    // ---------- fechamento ----------

    /** #51: elemento nulo na lista de contagens é 400, não 500. */
    @Test
    void contagemNulaNoFechamentoDa400() throws Exception {
        long caixa = abrir(OP1, "100");
        fechar(caixa, OP1, "[null]").andExpect(status().isBadRequest());
        fechar(caixa, OP1, "[{\"forma\":\"DINHEIRO\",\"valorContado\":100},null]").andExpect(status().isBadRequest());
        assertThat(caixasAbertos()).isEqualTo(1);
    }

    /** #60: o banco amarra diferença = contado − esperado, exige quem fechou e não aceita totais no caixa aberto. */
    @Test
    void bancoRecusaFechamentoIncoerente() throws Exception {
        long fechado = abrir(OP1, "100");
        fechar(fechado, OP1, SO_DINHEIRO_100).andExpect(status().isOk());
        long aberto = abrir(OP2, "50");

        assertThatThrownBy(() -> jdbc.update(
                "UPDATE conferencias_caixa SET diferenca = diferenca + 1 WHERE caixa_id = ?", fechado))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE caixas SET diferenca = diferenca + 1 WHERE id = ?", fechado))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE caixas SET fechado_por = NULL WHERE id = ?", fechado))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE caixas SET total_esperado = 0 WHERE id = ?", aberto))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void fechamentoMostraEsperadoContadoEDiferencaPorForma() throws Exception {
        long caixa = abrir(OP1, "100");
        suprimento(caixa, OP1, "50").andExpect(status().isOk());
        sangria(caixa, OP1, "30").andExpect(status().isOk());

        // dinheiro esperado 120 (100 + 50 - 30), contado 115: falta 5; PIX contado 10 sem venda: sobra 10
        String corpo = postJson("/api/caixas/{id}/fechar", OP1, """
                        {"contagens":[{"forma":"DINHEIRO","valorContado":115.00},
                                      {"forma":"PIX","valorContado":10}],
                         "observacao":"Conferido com o gerente"}""", caixa)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FECHADO"))
                .andExpect(jsonPath("$.fechadoPor").value("op1"))
                .andExpect(jsonPath("$.observacaoFechamento").value("Conferido com o gerente"))
                .andExpect(jsonPath("$.totalEsperado").value(120.00))
                .andExpect(jsonPath("$.totalContado").value(125.00))
                .andExpect(jsonPath("$.diferenca").value(5.00))
                .andExpect(jsonPath("$.conferencias.length()").value(4))
                .andReturn().getResponse().getContentAsString();

        JsonNode fechado = json.readTree(corpo);
        JsonNode dinheiro = conferencia(fechado, "DINHEIRO");
        assertThat(dinheiro.get("valorEsperado").decimalValue()).isEqualByComparingTo("120");
        assertThat(dinheiro.get("valorContado").decimalValue()).isEqualByComparingTo("115");
        assertThat(dinheiro.get("diferenca").decimalValue()).isEqualByComparingTo("-5");
        JsonNode pix = conferencia(fechado, "PIX");
        assertThat(pix.get("valorEsperado").decimalValue()).isEqualByComparingTo("0");
        assertThat(pix.get("diferenca").decimalValue()).isEqualByComparingTo("10");
        JsonNode credito = conferencia(fechado, "CREDITO"); // não informado: contado 0
        assertThat(credito.get("valorContado").decimalValue()).isEqualByComparingTo("0");
        assertThat(credito.get("diferenca").decimalValue()).isEqualByComparingTo("0");

        // gravado: a consulta posterior traz a mesma conferência
        mvc.perform(get("/api/caixas/{id}", caixa).with(OP1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.diferenca").value(5.00))
                .andExpect(jsonPath("$.conferencias.length()").value(4));
        assertThat(jdbc.queryForObject("SELECT diferenca FROM conferencias_caixa WHERE forma_pagamento = 'DINHEIRO'",
                BigDecimal.class)).isEqualByComparingTo("-5");
    }

    @Test
    void fechamentoRecusaFormaRepetidaOuSemContagem() throws Exception {
        long caixa = abrir(OP1, "100");

        fechar(caixa, OP1, "[{\"forma\":\"PIX\",\"valorContado\":1},{\"forma\":\"PIX\",\"valorContado\":2}]")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.contagens").value(containsString("PIX")));
        fechar(caixa, OP1, "[]")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.contagens").exists());
        // negativo só fora do dinheiro (auditoria #39): a gaveta negativa é regra do domínio, 422
        fechar(caixa, OP1, "[{\"forma\":\"DINHEIRO\",\"valorContado\":-1}]")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(containsString("DINHEIRO")));

        assertThat(caixasAbertos()).isEqualTo(1);
    }

    @Test
    void caixaFechadoNaoAceitaMovimentoNemNovoFechamento() throws Exception {
        long caixa = abrir(OP1, "100");
        fechar(caixa, OP1, SO_DINHEIRO_100).andExpect(status().isOk());

        sangria(caixa, OP1, "10").andExpect(status().isUnprocessableEntity());
        suprimento(caixa, OP1, "10").andExpect(status().isUnprocessableEntity());
        fechar(caixa, OP1, SO_DINHEIRO_100).andExpect(status().isUnprocessableEntity());

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM conferencias_caixa", Integer.class)).isEqualTo(4);
    }

    // ---------- de quem é o caixa ----------

    @Test
    void operadorNaoVeNemMexeNoCaixaDeOutro() throws Exception {
        long caixaOp1 = abrir(OP1, "100");

        mvc.perform(get("/api/caixas/{id}", caixaOp1).with(OP2)).andExpect(status().isNotFound());
        sangria(caixaOp1, OP2, "10").andExpect(status().isNotFound());
        suprimento(caixaOp1, OP2, "10").andExpect(status().isNotFound());
        fechar(caixaOp1, OP2, SO_DINHEIRO_100).andExpect(status().isNotFound());

        assertThat(caixasAbertos()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM movimentos_caixa", Integer.class)).isZero();
    }

    @Test
    void vendasConsultaCaixaDeOutroMasSoOperaOProprio() throws Exception {
        long caixaOp1 = abrir(OP1, "100");

        mvc.perform(get("/api/caixas/{id}", caixaOp1).with(VENDEDOR))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.operador").value("op1"));
        sangria(caixaOp1, VENDEDOR, "10").andExpect(status().isNotFound());
        fechar(caixaOp1, VENDEDOR, SO_DINHEIRO_100).andExpect(status().isNotFound());
    }

    /** Operador foi embora sem fechar: o ADMIN fecha, e fica registrado quem fechou. */
    @Test
    void adminOperaEFechaCaixaDeOutroOperador() throws Exception {
        long caixaOp1 = abrir(OP1, "100");

        sangria(caixaOp1, ADMIN, "40")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.movimentos[0].usuario").value("admin"));
        fechar(caixaOp1, ADMIN, "[{\"forma\":\"DINHEIRO\",\"valorContado\":60}]")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.operador").value("op1"))
                .andExpect(jsonPath("$.fechadoPor").value("admin"))
                .andExpect(jsonPath("$.diferenca").value(0));
    }

    @Test
    void perfilCaixaListaSoOsProprios() throws Exception {
        long caixaOp1 = abrir(OP1, "100");
        abrir(OP2, "100");

        mvc.perform(get("/api/caixas").with(OP1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(caixaOp1));
        // o filtro por operador não abre brecha para o CAIXA
        mvc.perform(get("/api/caixas").param("operador", "op2").with(OP1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].operador").value("op1"));
        mvc.perform(get("/api/caixas").with(VENDEDOR))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2));
        mvc.perform(get("/api/caixas").param("operador", "op2").param("status", "ABERTO").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].operador").value("op2"));
    }

    @Test
    void caixaAtualEhOAbertoDeQuemEstaLogado() throws Exception {
        mvc.perform(get("/api/caixas/atual").with(OP1)).andExpect(status().isNotFound());

        long caixa = abrir(OP1, "100");
        abrir(OP2, "50");

        mvc.perform(get("/api/caixas/atual").with(OP1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(caixa));

        fechar(caixa, OP1, SO_DINHEIRO_100).andExpect(status().isOk());
        mvc.perform(get("/api/caixas/atual").with(OP1)).andExpect(status().isNotFound());
    }
}
