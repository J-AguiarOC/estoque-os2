package com.estoque.model;

import com.estoque.exception.BusinessException;
import com.estoque.util.Dinheiro;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

    @Column(nullable = false)
    private int quantidadeEstoque;

    @Column(nullable = false)
    private int estoqueMinimo;

    @Column(nullable = false)
    private boolean ativo = true;

    /** Trava otimista: segunda linha de defesa contra atualizações concorrentes. */
    @Version
    private Long version;

    protected Produto() {
    }

    public Produto(String sku, String nome, String descricao, BigDecimal precoCusto,
                   BigDecimal precoVenda, int estoqueMinimo) {
        preencher(sku, nome, descricao, precoCusto, precoVenda, estoqueMinimo);
    }

    public static String normalizarSku(String sku) {
        return sku.trim().toUpperCase(Locale.ROOT);
    }

    public void atualizar(String sku, String nome, String descricao, BigDecimal precoCusto,
                          BigDecimal precoVenda, int estoqueMinimo) {
        preencher(sku, nome, descricao, precoCusto, precoVenda, estoqueMinimo);
    }

    private void preencher(String sku, String nome, String descricao, BigDecimal precoCusto,
                           BigDecimal precoVenda, int estoqueMinimo) {
        this.sku = normalizarSku(sku);
        this.nome = nome.trim();
        this.descricao = descricao;
        this.precoCusto = Dinheiro.de(precoCusto);
        this.precoVenda = Dinheiro.de(precoVenda);
        this.estoqueMinimo = estoqueMinimo;
    }

    public void baixar(int quantidade) {
        exigirPositiva(quantidade);
        if (quantidade > quantidadeEstoque) {
            throw new BusinessException(
                    "Estoque insuficiente para %s - %s (disponível %d, solicitado %d)"
                            .formatted(sku, nome, quantidadeEstoque, quantidade));
        }
        quantidadeEstoque -= quantidade;
    }

    public void repor(int quantidade) {
        exigirPositiva(quantidade);
        if ((long) quantidadeEstoque + quantidade > Integer.MAX_VALUE) {
            throw new BusinessException("Quantidade em estoque excede o limite permitido");
        }
        quantidadeEstoque += quantidade;
    }

    public void inativar() {
        this.ativo = false;
    }

    public boolean abaixoDoMinimo() {
        return quantidadeEstoque <= estoqueMinimo;
    }

    private static void exigirPositiva(int quantidade) {
        if (quantidade <= 0) {
            throw new BusinessException("A quantidade deve ser maior que zero");
        }
    }

    public Long getId() { return id; }
    public String getSku() { return sku; }
    public String getNome() { return nome; }
    public String getDescricao() { return descricao; }
    public BigDecimal getPrecoCusto() { return precoCusto; }
    public BigDecimal getPrecoVenda() { return precoVenda; }
    public int getQuantidadeEstoque() { return quantidadeEstoque; }
    public int getEstoqueMinimo() { return estoqueMinimo; }
    public boolean isAtivo() { return ativo; }
}
