package com.estoque.model;

import com.estoque.exception.BusinessException;
import com.estoque.util.Dinheiro;
import com.estoque.util.Quantidade;
import com.estoque.util.Formato;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;

/**
 * Item vendido, com cópia de SKU, nome, unidade e preços do momento da venda. Só mudam o quanto já
 * foi devolvido (quantidade e valor), pela {@link Venda}.
 */
@Entity
@Table(name = "itens_venda")
public class ItemVenda {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "venda_id", nullable = false, updatable = false)
    private Venda venda;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "produto_id", nullable = false, updatable = false)
    private Produto produto;

    @Column(nullable = false, length = 50, updatable = false)
    private String sku;

    @Column(nullable = false, length = 120, updatable = false)
    private String nome;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 3, updatable = false)
    private UnidadeMedida unidade;

    @Column(nullable = false, precision = 15, scale = 3, updatable = false)
    private BigDecimal quantidade;

    /** Preço de venda do cadastro no momento da venda. */
    @Column(nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal precoTabela;

    /** Preço praticado (igual ao de tabela, salvo alteração pelo ADMIN). */
    @Column(nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal precoUnitario;

    /** precoUnitario x quantidade, 2 casas. */
    @Column(nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal subtotal;

    @Column(nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal desconto;

    @Column(nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal total;

    @Column(nullable = false, precision = 15, scale = 3)
    private BigDecimal quantidadeDevolvida = Quantidade.ZERO;

    /** Valor líquido (com a parte do desconto da venda) já devolvido ao cliente. */
    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal valorDevolvido = Dinheiro.ZERO;

    protected ItemVenda() {
    }

    ItemVenda(Venda venda, Produto produto, BigDecimal quantidade, BigDecimal precoUnitario, BigDecimal desconto) {
        if (!produto.isAtivo()) {
            throw new BusinessException("Produto %s está inativo".formatted(produto.getSku()));
        }
        this.venda = venda;
        this.produto = produto;
        this.sku = produto.getSku();
        this.nome = produto.getNome();
        this.unidade = produto.getUnidade();
        this.quantidade = produto.validarQuantidade(quantidade);
        this.precoTabela = produto.getPrecoVenda();
        this.precoUnitario = Dinheiro.de(precoUnitario == null ? produto.getPrecoVenda() : precoUnitario);
        if (this.precoUnitario.signum() < 0) {
            throw new BusinessException("Preço do produto %s não pode ser negativo".formatted(sku));
        }
        this.subtotal = Dinheiro.de(this.precoUnitario.multiply(this.quantidade));
        this.desconto = Dinheiro.de(desconto);
        if (this.desconto.signum() < 0) {
            throw new BusinessException("Desconto do produto %s não pode ser negativo".formatted(sku));
        }
        if (this.desconto.compareTo(subtotal) > 0) {
            throw new BusinessException("Desconto do produto %s (%s) maior que o valor do item (%s)"
                    .formatted(sku, Formato.reais(this.desconto), Formato.reais(subtotal)));
        }
        this.total = subtotal.subtract(this.desconto);
    }

    /** Quantidade que ainda pode ser devolvida. */
    public BigDecimal restante() {
        return quantidade.subtract(quantidadeDevolvida);
    }

    void registrarDevolucao(BigDecimal quantidadeDevolvidaAgora, BigDecimal valor) {
        if (quantidadeDevolvidaAgora.compareTo(restante()) > 0) {
            throw new IllegalStateException("Devolução acima do vendido no item " + sku);
        }
        this.quantidadeDevolvida = quantidadeDevolvida.add(quantidadeDevolvidaAgora);
        this.valorDevolvido = valorDevolvido.add(valor);
    }

    public boolean precoAlterado() {
        return precoUnitario.compareTo(precoTabela) != 0;
    }

    public Long getId() { return id; }
    public Produto getProduto() { return produto; }
    public String getSku() { return sku; }
    public String getNome() { return nome; }
    public UnidadeMedida getUnidade() { return unidade; }
    public BigDecimal getQuantidade() { return quantidade; }
    public BigDecimal getPrecoTabela() { return precoTabela; }
    public BigDecimal getPrecoUnitario() { return precoUnitario; }
    public BigDecimal getSubtotal() { return subtotal; }
    public BigDecimal getDesconto() { return desconto; }
    public BigDecimal getTotal() { return total; }
    public BigDecimal getQuantidadeDevolvida() { return quantidadeDevolvida; }
    public BigDecimal getValorDevolvido() { return valorDevolvido; }
}
