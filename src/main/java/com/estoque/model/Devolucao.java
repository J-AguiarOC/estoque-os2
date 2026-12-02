package com.estoque.model;

import com.estoque.util.Dinheiro;
import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Cancelamento ou devolução de uma venda: o que voltou ao estoque, quanto voltou ao cliente e por quê.
 * Imutável; criado só pela {@link Venda}.
 */
@Entity
@Table(name = "devolucoes")
public class Devolucao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "venda_id", nullable = false, updatable = false)
    private Venda venda;

    /** De onde saiu o reembolso. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "caixa_id", nullable = false, updatable = false)
    private Caixa caixa;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12, updatable = false)
    private TipoDevolucao tipo;

    @Column(nullable = false, length = 255, updatable = false)
    private String motivo;

    @Column(nullable = false, length = 50, updatable = false)
    private String usuarioLogin;

    @Column(nullable = false, updatable = false)
    private LocalDateTime dataHora;

    @Column(nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal valor;

    @OneToMany(mappedBy = "devolucao", cascade = CascadeType.ALL)
    @OrderBy("id")
    private List<ItemDevolucao> itens = new ArrayList<>();

    @OneToMany(mappedBy = "devolucao", cascade = CascadeType.ALL)
    @OrderBy("id")
    private List<Reembolso> reembolsos = new ArrayList<>();

    protected Devolucao() {
    }

    Devolucao(Venda venda, Caixa caixa, TipoDevolucao tipo, String motivo, String usuarioLogin) {
        this.venda = venda;
        this.caixa = caixa;
        this.tipo = tipo;
        this.motivo = motivo;
        this.usuarioLogin = usuarioLogin;
        this.dataHora = LocalDateTime.now();
        this.valor = Dinheiro.ZERO;
    }

    void adicionarItem(ItemVenda item, BigDecimal quantidade, BigDecimal valorItem) {
        itens.add(new ItemDevolucao(this, item, quantidade, valorItem));
        valor = valor.add(valorItem);
    }

    void adicionarReembolso(FormaPagamento forma, BigDecimal valorReembolso) {
        reembolsos.add(new Reembolso(this, forma, valorReembolso));
    }

    public BigDecimal reembolsadoEm(FormaPagamento forma) {
        return reembolsos.stream().filter(r -> r.getForma() == forma).map(Reembolso::getValor)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public Long getId() { return id; }
    public Venda getVenda() { return venda; }
    public Caixa getCaixa() { return caixa; }
    public TipoDevolucao getTipo() { return tipo; }
    public String getMotivo() { return motivo; }
    public String getUsuarioLogin() { return usuarioLogin; }
    public LocalDateTime getDataHora() { return dataHora; }
    public BigDecimal getValor() { return valor; }
    public List<ItemDevolucao> getItens() { return Collections.unmodifiableList(itens); }
    public List<Reembolso> getReembolsos() { return Collections.unmodifiableList(reembolsos); }
}
