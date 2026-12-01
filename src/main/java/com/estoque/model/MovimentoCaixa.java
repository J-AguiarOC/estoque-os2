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
import java.time.LocalDateTime;

/** Sangria ou suprimento. Imutável: criado só pelo {@link Caixa}. */
@Entity
@Table(name = "movimentos_caixa")
public class MovimentoCaixa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "caixa_id", nullable = false, updatable = false)
    private Caixa caixa;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10, updatable = false)
    private TipoMovimentoCaixa tipo;

    @Column(nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal valor;

    @Column(nullable = false, length = 255, updatable = false)
    private String motivo;

    @Column(nullable = false, length = 50, updatable = false)
    private String usuarioLogin;

    @Column(nullable = false, updatable = false)
    private LocalDateTime dataHora;

    protected MovimentoCaixa() {
    }

    MovimentoCaixa(Caixa caixa, TipoMovimentoCaixa tipo, BigDecimal valor, String motivo, String usuarioLogin) {
        this.caixa = caixa;
        this.tipo = tipo;
        this.valor = valor;
        this.motivo = motivo;
        this.usuarioLogin = usuarioLogin;
        this.dataHora = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public TipoMovimentoCaixa getTipo() { return tipo; }
    public BigDecimal getValor() { return valor; }
    public String getMotivo() { return motivo; }
    public String getUsuarioLogin() { return usuarioLogin; }
    public LocalDateTime getDataHora() { return dataHora; }
}
