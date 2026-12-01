package com.estoque.model;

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
 * Pagamento de uma venda. {@code valor} é a parte aplicada à venda (é o que o fechamento do caixa soma);
 * {@code valorRecebido} só difere no dinheiro: a diferença é o troco.
 */
@Entity
@Table(name = "pagamentos")
public class Pagamento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "venda_id", nullable = false, updatable = false)
    private Venda venda;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10, updatable = false)
    private FormaPagamento forma;

    @Column(nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal valor;

    @Column(nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal valorRecebido;

    protected Pagamento() {
    }

    Pagamento(Venda venda, FormaPagamento forma, BigDecimal valor, BigDecimal valorRecebido) {
        this.venda = venda;
        this.forma = forma;
        this.valor = valor;
        this.valorRecebido = valorRecebido;
    }

    public Long getId() { return id; }
    public FormaPagamento getForma() { return forma; }
    public BigDecimal getValor() { return valor; }
    public BigDecimal getValorRecebido() { return valorRecebido; }
}
