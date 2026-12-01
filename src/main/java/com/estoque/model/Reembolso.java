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

/** Dinheiro devolvido ao cliente numa forma de pagamento; o fechamento do caixa desconta por forma. */
@Entity
@Table(name = "reembolsos")
public class Reembolso {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "devolucao_id", nullable = false, updatable = false)
    private Devolucao devolucao;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10, updatable = false)
    private FormaPagamento forma;

    @Column(nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal valor;

    protected Reembolso() {
    }

    Reembolso(Devolucao devolucao, FormaPagamento forma, BigDecimal valor) {
        this.devolucao = devolucao;
        this.forma = forma;
        this.valor = valor;
    }

    public Long getId() { return id; }
    public FormaPagamento getForma() { return forma; }
    public BigDecimal getValor() { return valor; }
}
