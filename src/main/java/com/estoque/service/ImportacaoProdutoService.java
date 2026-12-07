package com.estoque.service;

import com.estoque.dto.ImportacaoProdutosResponse;
import com.estoque.dto.ImportacaoProdutosResponse.ErroLinha;
import com.estoque.dto.ImportacaoProdutosResponse.Previa;
import com.estoque.dto.ProdutoRequest;
import com.estoque.exception.BusinessException;
import com.estoque.model.OrigemMovimentacao;
import com.estoque.model.Produto;
import com.estoque.model.TipoMovimentacao;
import com.estoque.repository.ProdutoRepository;
import com.estoque.service.PlanilhaProdutos.Erro;
import com.estoque.service.PlanilhaProdutos.Leitura;
import com.estoque.service.PlanilhaProdutos.Linha;
import com.estoque.util.Quantidade;
import jakarta.persistence.EntityManager;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Carga de produtos novos por planilha CSV (formato em {@link PlanilhaProdutos}). Tudo ou nada: com qualquer
 * erro nenhuma linha é gravada. O estoque inicial entra como movimentação de ENTRADA pelo {@link EstoqueService}
 * (histórico e saldo como numa entrada manual), ao preço de custo da linha.
 * SKU já cadastrado é erro da linha: a importação só cria, alteração é pela tela do produto. Como no cadastro
 * pela tela, criar produto não vai para a auditoria; a movimentação do estoque inicial guarda quem importou.
 */
@Service
public class ImportacaoProdutoService {

    static final String OBSERVACAO = "Importação de planilha";
    private static final int LOTE = 100;

    private final ProdutoService produtoService;
    private final ProdutoRepository produtos;
    private final EstoqueService estoque;
    private final Validator validator;
    private final EntityManager em;

    public ImportacaoProdutoService(ProdutoService produtoService, ProdutoRepository produtos, EstoqueService estoque,
                                    Validator validator, EntityManager em) {
        this.produtoService = produtoService;
        this.produtos = produtos;
        this.estoque = estoque;
        this.validator = validator;
        this.em = em;
    }

    @Transactional
    public ImportacaoProdutosResponse importar(byte[] arquivo, boolean simular) {
        if (arquivo == null || arquivo.length == 0) {
            throw new BusinessException("Nenhum arquivo enviado");
        }
        Leitura leitura = PlanilhaProdutos.ler(arquivo);
        List<Erro> erros = new ArrayList<>(leitura.erros());
        List<Linha> validas = conferir(leitura.linhas(), erros);
        erros.sort(Comparator.comparingInt(Erro::linha));

        int importados = 0;
        if (!simular && erros.isEmpty()) {
            gravar(validas);
            importados = validas.size();
        }
        return new ImportacaoProdutosResponse(simular, leitura.linhas().size() + leitura.erros().size(),
                validas.size(), importados, leitura.colunasIgnoradas(), erros.size(),
                erros.stream().limit(ImportacaoProdutosResponse.MAXIMO_ERROS)
                        .map(e -> new ErroLinha(e.linha(), e.mensagem())).toList(),
                validas.stream().limit(ImportacaoProdutosResponse.MAXIMO_PREVIA).map(ImportacaoProdutoService::previa)
                        .toList());
    }

    /** Regras que dependem do banco ou do domínio; devolve as linhas sem erro e acrescenta os erros às demais. */
    private List<Linha> conferir(List<Linha> linhas, List<Erro> erros) {
        Map<String, Integer> skus = new HashMap<>();
        Map<String, Integer> codigos = new HashMap<>();
        List<Linha> validas = new ArrayList<>();
        for (Linha l : linhas) {
            List<String> problemas = new ArrayList<>();
            ProdutoRequest req = l.produto();
            Set<ConstraintViolation<ProdutoRequest>> violacoes = validator.validate(req);
            violacoes.stream().sorted(Comparator.comparing(v -> v.getPropertyPath().toString()))
                    .forEach(v -> problemas.add(campo(v.getPropertyPath().toString()) + " " + v.getMessage()));
            if (violacoes.isEmpty()) {
                dominio(l, problemas);
            }
            if (req.sku() != null && !req.sku().isBlank()) {
                String sku = Produto.normalizarSku(req.sku());
                Integer anterior = skus.putIfAbsent(sku, l.linha());
                if (anterior != null) {
                    problemas.add("sku %s repetido (já na linha %d)".formatted(sku, anterior));
                } else if (produtos.existsBySku(sku)) {
                    problemas.add("sku %s já cadastrado".formatted(sku));
                }
            }
            if (req.codigoBarras() != null) {
                Integer anterior = codigos.putIfAbsent(req.codigoBarras(), l.linha());
                if (anterior != null) {
                    problemas.add("codigo_barras %s repetido (já na linha %d)".formatted(req.codigoBarras(), anterior));
                } else if (produtos.existsByCodigoBarras(req.codigoBarras())) {
                    problemas.add("codigo_barras %s já cadastrado em outro produto".formatted(req.codigoBarras()));
                }
            }
            if (problemas.isEmpty()) {
                validas.add(l);
            } else {
                erros.add(new Erro(l.linha(), String.join("; ", problemas)));
            }
        }
        return validas;
    }

    /** As mesmas regras do cadastro pela tela (unidade inteira, casas da quantidade), sem gravar. */
    private static void dominio(Linha l, List<String> problemas) {
        ProdutoRequest req = l.produto();
        try {
            Produto p = new Produto(req.sku(), req.nome(), req.descricao(), req.precoCusto(), req.precoVenda(),
                    req.estoqueMinimo(), req.unidade());
            if (l.estoqueInicial().signum() > 0) {
                BigDecimal q = p.validarQuantidade(l.estoqueInicial());
                if (q.compareTo(Quantidade.MAXIMO) > 0) {
                    problemas.add("estoque_inicial excede o limite permitido");
                }
            }
        } catch (BusinessException e) {
            problemas.add(e.getMessage());
        }
    }

    /**
     * Cria todos os produtos e só depois dá as entradas, travando cada produto com FOR UPDATE em ordem de id.
     * O contexto é limpo entre as fases: um produto recém-criado continuaria na memória sem o lock registrado.
     */
    private void gravar(List<Linha> linhas) {
        Map<Long, BigDecimal> entradas = new TreeMap<>();
        int feitas = 0;
        for (Linha l : linhas) {
            Long id = produtoService.criar(l.produto()).id();
            if (l.estoqueInicial().signum() > 0) {
                entradas.put(id, l.estoqueInicial());
            }
            esvaziarACadaLote(++feitas);
        }
        em.flush();
        em.clear();
        feitas = 0;
        for (Map.Entry<Long, BigDecimal> entrada : entradas.entrySet()) {
            Produto p = produtos.findByIdForUpdate(entrada.getKey()).orElseThrow();
            estoque.aplicar(p, TipoMovimentacao.ENTRADA, entrada.getValue(), p.getPrecoCusto(),
                    OrigemMovimentacao.MANUAL, null, OBSERVACAO);
            esvaziarACadaLote(++feitas);
        }
    }

    /**
     * Sem isto, cada consulta revisa tudo o que já foi criado e o tempo cresce com o quadrado das linhas.
     * As travas no banco valem até o fim da transação, com o contexto vazio ou não.
     */
    private void esvaziarACadaLote(int feitas) {
        if (feitas % LOTE == 0) {
            em.flush();
            em.clear();
        }
    }

    private static Previa previa(Linha l) {
        ProdutoRequest r = l.produto();
        return new Previa(l.linha(), Produto.normalizarSku(r.sku()), r.nome().trim(), r.codigoBarras(),
                r.precoVenda(), r.unidade(), l.estoqueInicial());
    }

    /** Nome do campo do DTO → nome da coluna da planilha. */
    private static String campo(String propriedade) {
        return switch (propriedade) {
            case "precoVenda" -> "preco_venda";
            case "precoCusto" -> "preco_custo";
            case "estoqueMinimo" -> "estoque_minimo";
            case "codigoBarras" -> "codigo_barras";
            default -> propriedade;
        };
    }
}
