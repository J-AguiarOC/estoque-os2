package com.estoque.model;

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

/** Quanto de um item da venda voltou nesta devolução, e por qual valor líquido. */
@Entity
@Table(name = "itens_devolucao")
public class ItemDevolucao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "devolucao_id", nullable = false, updatable = false)
    private Devolucao devolucao;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "item_venda_id", nullable = false, updatable = false)
    private ItemVenda itemVenda;

    @Column(nullable = false, precision = 15, scale = 3, updatable = false)
    private BigDecimal quantidade;

    @Column(nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal valor;

    protected ItemDevolucao() {
    }

    ItemDevolucao(Devolucao devolucao, ItemVenda itemVenda, BigDecimal quantidade, BigDecimal valor) {
        this.devolucao = devolucao;
        this.itemVenda = itemVenda;
        this.quantidade = quantidade;
        this.valor = valor;
    }

    public Long getId() { return id; }
    public Devolucao getDevolucao() { return devolucao; }
    public ItemVenda getItemVenda() { return itemVenda; }
    public BigDecimal getQuantidade() { return quantidade; }
    public BigDecimal getValor() { return valor; }
}
