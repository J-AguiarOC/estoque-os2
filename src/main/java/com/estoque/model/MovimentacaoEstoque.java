package com.estoque.model;

import com.estoque.util.Dinheiro;
import com.estoque.util.Quantidade;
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

/** Registro imutável (kardex): quanto, a que preço e qual o saldo depois do movimento. */
@Entity
@Table(name = "movimentacoes_estoque")
public class MovimentacaoEstoque {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "produto_id", nullable = false, updatable = false)
    private Produto produto;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10, updatable = false)
    private TipoMovimentacao tipo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private OrigemMovimentacao origem;

    @Column(nullable = false, precision = 15, scale = 3, updatable = false)
    private BigDecimal quantidade;

    @Column(nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal precoUnitario;

    /** quantidade x precoUnitario (arredondado a 2 casas), gravado para o relatório somar direto no banco. */
    @Column(nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal valorTotal;

    @Column(nullable = false, precision = 15, scale = 3, updatable = false)
    private BigDecimal saldoApos;

    @Column(updatable = false)
    private Long ordemServicoId;

    @Column(updatable = false)
    private Long vendaId;

    /** Quem fez a movimentação (nulo nas antigas e em rotina interna). */
    @Column(name = "usuario_login", length = 50, updatable = false)
    private String usuarioLogin;

    @Column(length = 255, updatable = false)
    private String observacao;

    @Column(nullable = false, updatable = false)
    private LocalDateTime dataMovimentacao;

    protected MovimentacaoEstoque() {
    }

    /**
     * @param referenciaId id do documento de origem: a OS (ORDEM_SERVICO) ou a venda (VENDA);
     *                     nulo nas movimentações manuais
     */
    public MovimentacaoEstoque(Produto produto, TipoMovimentacao tipo, OrigemMovimentacao origem,
                               BigDecimal quantidade, BigDecimal precoUnitario, BigDecimal saldoApos,
                               Long referenciaId, String observacao, String usuarioLogin) {
        if ((origem == OrigemMovimentacao.MANUAL) != (referenciaId == null)) {
            throw new IllegalArgumentException("Origem %s com referência %s".formatted(origem, referenciaId));
        }
        this.produto = produto;
        this.tipo = tipo;
        this.origem = origem;
        this.quantidade = Quantidade.de(quantidade);
        this.precoUnitario = Dinheiro.de(precoUnitario);
        this.valorTotal = Dinheiro.de(this.precoUnitario.multiply(this.quantidade));
        this.saldoApos = Quantidade.de(saldoApos);
        this.ordemServicoId = origem == OrigemMovimentacao.ORDEM_SERVICO ? referenciaId : null;
        this.vendaId = origem == OrigemMovimentacao.VENDA ? referenciaId : null;
        this.observacao = observacao;
        this.usuarioLogin = usuarioLogin;
        this.dataMovimentacao = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Produto getProduto() { return produto; }
    public TipoMovimentacao getTipo() { return tipo; }
    public OrigemMovimentacao getOrigem() { return origem; }
    public BigDecimal getQuantidade() { return quantidade; }
    public BigDecimal getPrecoUnitario() { return precoUnitario; }
    public BigDecimal getValorTotal() { return valorTotal; }
    public BigDecimal getSaldoApos() { return saldoApos; }
    public Long getOrdemServicoId() { return ordemServicoId; }
    public Long getVendaId() { return vendaId; }
    public String getObservacao() { return observacao; }
    public String getUsuarioLogin() { return usuarioLogin; }
    public LocalDateTime getDataMovimentacao() { return dataMovimentacao; }
}
