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

/** Linha da conferência de fechamento: esperado x contado de uma forma de pagamento. */
@Entity
@Table(name = "conferencias_caixa")
public class ConferenciaCaixa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "caixa_id", nullable = false, updatable = false)
    private Caixa caixa;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10, updatable = false)
    private FormaPagamento formaPagamento;

    @Column(nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal valorEsperado;

    @Column(nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal valorContado;

    /** contado - esperado: positiva é sobra, negativa é falta. */
    @Column(nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal diferenca;

    protected ConferenciaCaixa() {
    }

    ConferenciaCaixa(Caixa caixa, FormaPagamento formaPagamento, BigDecimal valorEsperado, BigDecimal valorContado) {
        this.caixa = caixa;
        this.formaPagamento = formaPagamento;
        this.valorEsperado = valorEsperado;
        this.valorContado = valorContado;
        this.diferenca = valorContado.subtract(valorEsperado);
    }

    public Long getId() { return id; }
    public FormaPagamento getFormaPagamento() { return formaPagamento; }
    public BigDecimal getValorEsperado() { return valorEsperado; }
    public BigDecimal getValorContado() { return valorContado; }
    public BigDecimal getDiferenca() { return diferenca; }
}
