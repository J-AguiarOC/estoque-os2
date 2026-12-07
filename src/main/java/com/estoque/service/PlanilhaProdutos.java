package com.estoque.service;

import com.estoque.dto.ProdutoRequest;
import com.estoque.exception.BusinessException;
import com.estoque.model.UnidadeMedida;
import com.estoque.util.CsvLeitor;
import com.estoque.util.CsvLeitor.Registro;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Converte a planilha de produtos (CSV) em pedidos de cadastro, sem banco: só formato e conversão.
 * Unicidade, regras do domínio e gravação ficam no {@link ImportacaoProdutoService}.
 *
 * <p>Cabeçalho obrigatório, colunas em qualquer ordem; o nome é comparado sem acento, maiúsculas, espaço ou hífen
 * ("Código de Barras" = "codigo_barras"). Colunas desconhecidas são ignoradas e listadas na resposta.
 */
public final class PlanilhaProdutos {

    public static final int MAXIMO_LINHAS = 5000;

    public enum Coluna {
        SKU(true, "sku", "referencia"),
        NOME(true, "nome", "produto", "nome_produto"),
        PRECO_VENDA(true, "preco_venda", "preco", "valor_venda", "preco_de_venda"),
        PRECO_CUSTO(false, "preco_custo", "custo", "preco_de_custo", "valor_custo"),
        CODIGO_BARRAS(false, "codigo_barras", "codigo_de_barras", "ean", "gtin"),
        ESTOQUE_INICIAL(false, "estoque_inicial", "estoque", "quantidade", "saldo"),
        ESTOQUE_MINIMO(false, "estoque_minimo", "minimo"),
        UNIDADE(false, "unidade", "un", "unidade_medida"),
        DESCRICAO(false, "descricao");

        final boolean obrigatoria;
        final List<String> nomes;

        Coluna(boolean obrigatoria, String... nomes) {
            this.obrigatoria = obrigatoria;
            this.nomes = List.of(nomes);
        }

        /** Nome no modelo (o primeiro). */
        public String nome() {
            return nomes.getFirst();
        }
    }

    /** Linha que virou pedido de cadastro; {@code linha} é a do arquivo (1 = cabeçalho). */
    public record Linha(int linha, ProdutoRequest produto, BigDecimal estoqueInicial) {
    }

    public record Erro(int linha, String mensagem) {
    }

    public record Leitura(List<Linha> linhas, List<Erro> erros, List<String> colunasIgnoradas) {
    }

    private PlanilhaProdutos() {
    }

    public static Leitura ler(byte[] arquivo) {
        List<Registro> registros = CsvLeitor.ler(arquivo);
        if (registros.isEmpty()) {
            throw new BusinessException("O arquivo está vazio");
        }
        if (registros.size() - 1 > MAXIMO_LINHAS) {
            throw new BusinessException("O arquivo tem %d produtos; o limite é %d por importação. Divida em partes."
                    .formatted(registros.size() - 1, MAXIMO_LINHAS));
        }
        Map<Coluna, Integer> posicoes = new LinkedHashMap<>();
        List<String> ignoradas = new ArrayList<>();
        List<String> cabecalho = registros.getFirst().celulas();
        for (int i = 0; i < cabecalho.size(); i++) {
            String original = cabecalho.get(i).trim();
            if (original.isEmpty()) {
                continue;
            }
            Coluna coluna = coluna(normalizar(original));
            if (coluna == null) {
                ignoradas.add(original);
            } else if (posicoes.putIfAbsent(coluna, i) != null) {
                throw new BusinessException("A coluna %s aparece mais de uma vez no cabeçalho".formatted(coluna.nome()));
            }
        }
        List<String> faltando = Arrays.stream(Coluna.values())
                .filter(c -> c.obrigatoria && !posicoes.containsKey(c)).map(Coluna::nome).toList();
        if (!faltando.isEmpty()) {
            throw new BusinessException("Faltam colunas obrigatórias no cabeçalho: %s. Use o modelo da tela de importação."
                    .formatted(String.join(", ", faltando)));
        }
        if (registros.size() == 1) {
            throw new BusinessException("O arquivo só tem o cabeçalho: nenhum produto para importar");
        }

        List<Linha> linhas = new ArrayList<>();
        List<Erro> erros = new ArrayList<>();
        for (Registro r : registros.subList(1, registros.size())) {
            List<String> problemas = new ArrayList<>();
            Linha linha = converter(r, posicoes, problemas);
            if (problemas.isEmpty()) {
                linhas.add(linha);
            } else {
                erros.add(new Erro(r.linha(), String.join("; ", problemas)));
            }
        }
        return new Leitura(linhas, erros, ignoradas);
    }

    private static Linha converter(Registro r, Map<Coluna, Integer> posicoes, List<String> problemas) {
        String sku = texto(r, posicoes, Coluna.SKU);
        String nome = texto(r, posicoes, Coluna.NOME);
        if (sku == null) {
            problemas.add("sku vazio");
        }
        if (nome == null) {
            problemas.add("nome vazio");
        }
        BigDecimal precoVenda = numero(r, posicoes, Coluna.PRECO_VENDA, problemas);
        if (precoVenda == null && texto(r, posicoes, Coluna.PRECO_VENDA) == null) {
            problemas.add("preco_venda vazio");
        }
        BigDecimal precoCusto = numero(r, posicoes, Coluna.PRECO_CUSTO, problemas);
        BigDecimal estoqueInicial = numero(r, posicoes, Coluna.ESTOQUE_INICIAL, problemas);
        BigDecimal estoqueMinimo = numero(r, posicoes, Coluna.ESTOQUE_MINIMO, problemas);
        String codigo = codigoBarras(texto(r, posicoes, Coluna.CODIGO_BARRAS), problemas);
        UnidadeMedida unidade = unidade(texto(r, posicoes, Coluna.UNIDADE), problemas);
        if (estoqueInicial != null && estoqueInicial.signum() < 0) {
            problemas.add("estoque_inicial não pode ser negativo");
        }
        ProdutoRequest req = new ProdutoRequest(sku, nome, texto(r, posicoes, Coluna.DESCRICAO),
                precoCusto == null ? BigDecimal.ZERO : precoCusto, precoVenda, estoqueMinimo, unidade, codigo);
        return new Linha(r.linha(), req, estoqueInicial == null ? BigDecimal.ZERO : estoqueInicial);
    }

    private static String texto(Registro r, Map<Coluna, Integer> posicoes, Coluna coluna) {
        Integer i = posicoes.get(coluna);
        if (i == null || i >= r.celulas().size()) {
            return null;
        }
        String valor = r.celulas().get(i).strip();
        return valor.isEmpty() ? null : valor;
    }

    private static BigDecimal numero(Registro r, Map<Coluna, Integer> posicoes, Coluna coluna, List<String> problemas) {
        String valor = texto(r, posicoes, coluna);
        if (valor == null) {
            return null;
        }
        try {
            return numero(valor);
        } catch (NumberFormatException e) {
            problemas.add("%s inválido ('%s')".formatted(coluna.nome(), valor));
            return null;
        }
    }

    /**
     * Número no formato da planilha: {@code 12,50}, {@code 1.234,56}, {@code R$ 12,50}, {@code 12.5}.
     * Com vírgula, ela é o decimal e os pontos são milhar. Sem vírgula, um ponto é o decimal ({@code 12.5},
     * {@code 0.250}), a não ser seguido de três dígitos ({@code 1.000} é mil, como o Excel grava), e vários são milhar.
     * Notação científica ({@code 7,89E+12}) é recusada.
     */
    static BigDecimal numero(String valor) {
        String v = valor.replace("R$", "").replaceAll("[\\s\\u00A0]", "");
        if (!v.matches("-?[\\d.,]+")) {
            throw new NumberFormatException(valor);
        }
        if (v.indexOf(',') >= 0) {
            if (v.indexOf(',') != v.lastIndexOf(',')) {
                throw new NumberFormatException(valor);
            }
            v = v.replace(".", "").replace(',', '.');
        } else if (v.indexOf('.') != v.lastIndexOf('.') || v.matches("-?[1-9]\\d{0,2}\\.\\d{3}")) {
            v = v.replace(".", "");
        }
        return new BigDecimal(v);
    }

    private static String codigoBarras(String valor, List<String> problemas) {
        if (valor == null) {
            return null;
        }
        if (valor.toUpperCase(Locale.ROOT).contains("E+")) {
            problemas.add("codigo_barras '%s' foi convertido em número pelo Excel; formate a coluna como Texto e digite de novo"
                    .formatted(valor));
            return null;
        }
        String codigo = valor.replaceAll("\\s", "");
        if (!codigo.matches("\\d{8,14}")) {
            problemas.add("codigo_barras deve ter de 8 a 14 dígitos (recebido '%s')".formatted(valor));
            return null;
        }
        return codigo;
    }

    private static UnidadeMedida unidade(String valor, List<String> problemas) {
        if (valor == null) {
            return UnidadeMedida.UN;
        }
        try {
            return UnidadeMedida.valueOf(valor.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            problemas.add("unidade '%s' inválida (use %s)".formatted(valor,
                    Arrays.stream(UnidadeMedida.values()).map(Enum::name).collect(Collectors.joining(", "))));
            return UnidadeMedida.UN;
        }
    }

    private static Coluna coluna(String nomeNormalizado) {
        for (Coluna c : Coluna.values()) {
            if (c.nomes.contains(nomeNormalizado)) {
                return c;
            }
        }
        return null;
    }

    /** "Código de Barras" → "codigo_de_barras". */
    static String normalizar(String nome) {
        String semAcento = Normalizer.normalize(nome, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return semAcento.toLowerCase(Locale.ROOT).trim().replaceAll("[\\s\\-]+", "_");
    }
}
