package com.estoque.model;

import com.estoque.exception.BusinessException;
import com.estoque.util.Dinheiro;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "itens_ordem_servico")
public class ItemOrdemServico {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ordem_servico_id", nullable = false)
    private OrdemServico ordemServico;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "produto_id", nullable = false)
    private Produto produto;

    @Column(nullable = false, precision = 15, scale = 3)
    private BigDecimal quantidade;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal precoUnitario;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal subtotal;

    protected ItemOrdemServico() {
    }

    ItemOrdemServico(OrdemServico ordemServico, Produto produto, BigDecimal quantidade, BigDecimal precoUnitario) {
        this.ordemServico = ordemServico;
        this.produto = produto;
        atualizar(quantidade, precoUnitario);
    }

    /** A quantidade é validada contra a unidade do produto (UN não aceita fração). */
    void atualizar(BigDecimal quantidade, BigDecimal precoUnitario) {
        this.quantidade = produto.validarQuantidade(quantidade);
        this.precoUnitario = Dinheiro.de(precoUnitario);
        this.subtotal = Dinheiro.de(this.precoUnitario.multiply(this.quantidade));
        if (this.subtotal.compareTo(OrdemServico.VALOR_MAXIMO) > 0) {
            throw new BusinessException("Subtotal da peça %s acima do máximo permitido".formatted(produto.getSku()));
        }
    }

    public Long getId() { return id; }
    public Produto getProduto() { return produto; }
    public BigDecimal getQuantidade() { return quantidade; }
    public BigDecimal getPrecoUnitario() { return precoUnitario; }
    public BigDecimal getSubtotal() { return subtotal; }
}
