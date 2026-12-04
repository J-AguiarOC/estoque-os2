package com.estoque.model;

import com.estoque.exception.BusinessException;
import com.estoque.util.Dinheiro;
import com.estoque.util.Quantidade;
import com.estoque.util.Formato;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.DynamicUpdate;

import java.math.BigDecimal;
import java.util.Locale;

/**
 * A quantidade em estoque só muda por baixar()/repor(), chamados pelo EstoqueService
 * (que também grava a movimentação). Não existe setter de quantidade.
 * Quantidades têm 3 casas ({@link Quantidade}); produto em unidade inteira (UN, G) recusa fração.
 */
@Entity
@Table(name = "produtos")
@DynamicUpdate // só os campos alterados entram no UPDATE
public class Produto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String sku;

    @Column(nullable = false, length = 120)
    private String nome;

    @Column(length = 255)
    private String descricao;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal precoCusto;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal precoVenda;

    @Column(nullable = false, precision = 15, scale = 3)
    private BigDecimal quantidadeEstoque = Quantidade.ZERO;

    @Column(nullable = false, precision = 15, scale = 3)
    private BigDecimal estoqueMinimo = Quantidade.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 3)
    private UnidadeMedida unidade = UnidadeMedida.UN;

    /** EAN/GTIN lido pelo leitor: opcional, único, 8 a 14 dígitos (zeros à esquerda contam). */
    @Column(length = 14, unique = true)
    private String codigoBarras;

    @Column(nullable = false)
    private boolean ativo = true;

    /** Trava otimista: segunda linha de defesa contra atualizações concorrentes. */
    @Version
    private Long version;

    protected Produto() {
    }

    public Produto(String sku, String nome, String descricao, BigDecimal precoCusto,
                   BigDecimal precoVenda, BigDecimal estoqueMinimo, UnidadeMedida unidade) {
        preencher(sku, nome, descricao, precoCusto, precoVenda, estoqueMinimo, unidade);
    }

    public static String normalizarSku(String sku) {
        return sku.trim().toUpperCase(Locale.ROOT);
    }

    /** Sem espaços; vazio vira null (produto sem código). Formato inválido: BusinessException. */
    public static String normalizarCodigoBarras(String codigo) {
        if (codigo == null || codigo.isBlank()) {
            return null;
        }
        String c = codigo.trim();
        if (!c.matches("\\d{8,14}")) {
            throw new BusinessException("Código de barras deve ter de 8 a 14 dígitos (recebido '%s')".formatted(c));
        }
        return c;
    }

    public void definirCodigoBarras(String codigo) {
        this.codigoBarras = normalizarCodigoBarras(codigo);
    }

    public void atualizar(String sku, String nome, String descricao, BigDecimal precoCusto,
                          BigDecimal precoVenda, BigDecimal estoqueMinimo, UnidadeMedida unidade) {
        preencher(sku, nome, descricao, precoCusto, precoVenda, estoqueMinimo, unidade);
    }

    private void preencher(String sku, String nome, String descricao, BigDecimal precoCusto,
                           BigDecimal precoVenda, BigDecimal estoqueMinimo, UnidadeMedida unidade) {
        UnidadeMedida novaUnidade = unidade == null ? UnidadeMedida.UN : unidade;
        BigDecimal novoMinimo = Quantidade.de(estoqueMinimo);
        if (novoMinimo.signum() < 0) {
            throw new BusinessException("O estoque mínimo não pode ser negativo");
        }
        if (!novaUnidade.fracionavel()) {
            if (!Quantidade.ehInteira(novoMinimo)) {
                throw new BusinessException("Produto em %s só aceita estoque mínimo inteiro".formatted(novaUnidade));
            }
            if (!Quantidade.ehInteira(quantidadeEstoque)) {
                throw new BusinessException("Não é possível mudar %s para %s: o saldo atual (%s) é fracionado"
                        .formatted(normalizarSku(sku), novaUnidade, Formato.quantidade(quantidadeEstoque, unidade)));
            }
        }
        this.sku = normalizarSku(sku);
        this.nome = nome.trim();
        this.descricao = descricao;
        this.precoCusto = Dinheiro.de(precoCusto);
        this.precoVenda = Dinheiro.de(precoVenda);
        this.estoqueMinimo = novoMinimo;
        this.unidade = novaUnidade;
    }

    public void baixar(BigDecimal quantidade) {
        BigDecimal q = validarQuantidade(quantidade);
        if (q.compareTo(quantidadeEstoque) > 0) {
            throw new BusinessException(
                    "Estoque insuficiente para %s - %s (disponível %s, solicitado %s)"
                            .formatted(sku, nome, formatar(quantidadeEstoque), formatar(q)));
        }
        quantidadeEstoque = quantidadeEstoque.subtract(q);
    }

    public void repor(BigDecimal quantidade) {
        BigDecimal q = validarQuantidade(quantidade);
        BigDecimal novo = quantidadeEstoque.add(q);
        if (novo.compareTo(Quantidade.MAXIMO) > 0) {
            throw new BusinessException("Quantidade em estoque excede o limite permitido");
        }
        quantidadeEstoque = novo;
    }

    /**
     * Confere se a quantidade serve para este produto (positiva, até 3 casas, inteira se a unidade
     * não for fracionável) e a devolve na escala padrão.
     */
    public BigDecimal validarQuantidade(BigDecimal quantidade) {
        if (quantidade == null || quantidade.signum() <= 0) {
            throw new BusinessException("A quantidade deve ser maior que zero");
        }
        BigDecimal q = Quantidade.de(quantidade);
        if (!unidade.fracionavel() && !Quantidade.ehInteira(q)) {
            throw new BusinessException("Produto %s é controlado em %s e só aceita quantidade inteira (recebido %s)"
                    .formatted(sku, unidade, Formato.quantidade(q, unidade)));
        }
        return q;
    }

    /** Ex.: {@code 1,250 KG}. */
    public String formatar(BigDecimal quantidade) {
        return Quantidade.formatar(quantidade, unidade);
    }

    public void inativar() {
        this.ativo = false;
    }

    public void reativar() {
        this.ativo = true;
    }

    public boolean abaixoDoMinimo() {
        return quantidadeEstoque.compareTo(estoqueMinimo) <= 0;
    }

    public Long getId() { return id; }
    public String getSku() { return sku; }
    public String getNome() { return nome; }
    public String getDescricao() { return descricao; }
    public BigDecimal getPrecoCusto() { return precoCusto; }
    public BigDecimal getPrecoVenda() { return precoVenda; }
    public BigDecimal getQuantidadeEstoque() { return quantidadeEstoque; }
    public BigDecimal getEstoqueMinimo() { return estoqueMinimo; }
    public UnidadeMedida getUnidade() { return unidade; }
    public String getCodigoBarras() { return codigoBarras; }
    public boolean isAtivo() { return ativo; }
}
