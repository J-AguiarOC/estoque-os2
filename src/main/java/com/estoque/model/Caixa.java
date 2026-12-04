package com.estoque.model;

import com.estoque.exception.BusinessException;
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
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Caixa de um operador. Regras:
 * <ul>
 *   <li>abre com fundo de troco &gt;= 0; um aberto por operador (garantido também pelo UNIQUE em
 *       {@code operador_aberto_id});</li>
 *   <li>sangria e suprimento exigem valor positivo e motivo; a sangria não pode passar do dinheiro em caixa;</li>
 *   <li>o fechamento grava, por forma de pagamento, o esperado, o contado e a diferença (contado - esperado);</li>
 *   <li>caixa fechado é imutável.</li>
 * </ul>
 * As vendas (etapa 4C) entram como parâmetro: o total recebido por forma de pagamento neste caixa.
 */
@Entity
@Table(name = "caixas")
public class Caixa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "operador_id", nullable = false, updatable = false)
    private Usuario operador;

    /** Igual ao operador enquanto aberto, nulo depois de fechado: é a coluna com UNIQUE. */
    @Column(name = "operador_aberto_id")
    private Long operadorAbertoId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private StatusCaixa status;

    @Column(nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal fundoTroco;

    @Column(nullable = false, updatable = false)
    private LocalDateTime dataAbertura;

    private LocalDateTime dataFechamento;

    @Column(length = 50)
    private String fechadoPor;

    @Column(length = 255)
    private String observacaoFechamento;

    @Column(precision = 14, scale = 2)
    private BigDecimal totalEsperado;

    @Column(precision = 14, scale = 2)
    private BigDecimal totalContado;

    @Column(precision = 14, scale = 2)
    private BigDecimal diferenca;

    @Version
    private Long version;

    @OneToMany(mappedBy = "caixa", cascade = CascadeType.ALL)
    @OrderBy("dataHora, id")
    private List<MovimentoCaixa> movimentos = new ArrayList<>();

    @OneToMany(mappedBy = "caixa", cascade = CascadeType.ALL)
    @OrderBy("id")
    private List<ConferenciaCaixa> conferencias = new ArrayList<>();

    protected Caixa() {
    }

    public static Caixa abrir(Usuario operador, BigDecimal fundoTroco) {
        if (fundoTroco == null || fundoTroco.signum() < 0) {
            throw new BusinessException("O fundo de troco não pode ser negativo");
        }
        Caixa c = new Caixa();
        c.operador = operador;
        c.operadorAbertoId = operador.getId();
        c.status = StatusCaixa.ABERTO;
        c.fundoTroco = Dinheiro.de(fundoTroco);
        c.dataAbertura = LocalDateTime.now();
        return c;
    }

    public MovimentoCaixa suprimento(BigDecimal valor, String motivo, String login) {
        return movimentar(TipoMovimentoCaixa.SUPRIMENTO, valor, motivo, login);
    }

    /** @param vendasEmDinheiro total já recebido em dinheiro neste caixa (líquido de troco) */
    public MovimentoCaixa sangria(BigDecimal valor, String motivo, String login, BigDecimal vendasEmDinheiro) {
        exigirAberto();
        BigDecimal v = valorPositivo(valor);
        if (v.compareTo(dinheiroEsperado(vendasEmDinheiro)) > 0) {
            // sem valores na mensagem (AUDITORIA #62): o fechamento é cego
            throw new BusinessException("Sangria maior que o dinheiro em caixa");
        }
        return movimentar(TipoMovimentoCaixa.SANGRIA, v, motivo, login);
    }

    /**
     * Fecha o caixa conferindo cada forma de pagamento. Forma não contada vale 0.
     * Esperado: DINHEIRO = fundo + suprimentos - sangrias + vendas em dinheiro; demais = vendas na forma.
     *
     * @param contado          valor contado pelo operador, por forma
     * @param vendasPorForma   total recebido em vendas deste caixa, por forma
     */
    public void fechar(Map<FormaPagamento, BigDecimal> contado, Map<FormaPagamento, BigDecimal> vendasPorForma,
                       String login, String observacao) {
        exigirAberto();
        BigDecimal somaEsperado = Dinheiro.ZERO;
        BigDecimal somaContado = Dinheiro.ZERO;
        for (FormaPagamento forma : FormaPagamento.values()) {
            BigDecimal vendas = vendasPorForma.getOrDefault(forma, Dinheiro.ZERO);
            BigDecimal esperado = forma == FormaPagamento.DINHEIRO ? dinheiroEsperado(vendas) : Dinheiro.de(vendas);
            BigDecimal contadoForma = Dinheiro.de(contado.getOrDefault(forma, Dinheiro.ZERO));
            // Fora do dinheiro o "contado" é o extrato da maquininha ou do banco, que fica negativo quando
            // o caixa estornou mais do que recebeu naquela forma (auditoria #39). Gaveta negativa não existe.
            if (forma == FormaPagamento.DINHEIRO && contadoForma.signum() < 0) {
                throw new BusinessException("O valor contado em %s não pode ser negativo".formatted(forma));
            }
            conferencias.add(new ConferenciaCaixa(this, forma, esperado, contadoForma));
            somaEsperado = somaEsperado.add(esperado);
            somaContado = somaContado.add(contadoForma);
        }
        this.totalEsperado = somaEsperado;
        this.totalContado = somaContado;
        this.diferenca = somaContado.subtract(somaEsperado);
        this.status = StatusCaixa.FECHADO;
        this.operadorAbertoId = null;
        this.dataFechamento = LocalDateTime.now();
        this.fechadoPor = login;
        this.observacaoFechamento = observacao == null || observacao.isBlank() ? null : observacao.trim();
    }

    /** Dinheiro que deveria estar na gaveta agora. */
    public BigDecimal dinheiroEsperado(BigDecimal vendasEmDinheiro) {
        BigDecimal saldo = fundoTroco.add(Dinheiro.de(vendasEmDinheiro));
        for (MovimentoCaixa m : movimentos) {
            saldo = m.getTipo() == TipoMovimentoCaixa.SUPRIMENTO ? saldo.add(m.getValor()) : saldo.subtract(m.getValor());
        }
        return saldo;
    }

    public boolean isAberto() {
        return status == StatusCaixa.ABERTO;
    }

    private MovimentoCaixa movimentar(TipoMovimentoCaixa tipo, BigDecimal valor, String motivo, String login) {
        exigirAberto();
        if (motivo == null || motivo.isBlank()) {
            throw new BusinessException("Informe o motivo da " + tipo.name().toLowerCase());
        }
        MovimentoCaixa m = new MovimentoCaixa(this, tipo, valorPositivo(valor), motivo.trim(), login);
        movimentos.add(m);
        return m;
    }

    private static BigDecimal valorPositivo(BigDecimal valor) {
        BigDecimal v = Dinheiro.de(valor);
        if (v.signum() <= 0) {
            throw new BusinessException("O valor deve ser maior que zero");
        }
        return v;
    }

    private void exigirAberto() {
        if (!isAberto()) {
            throw new BusinessException("Caixa %d está fechado e não pode ser alterado".formatted(id));
        }
    }

    public Long getId() { return id; }
    public Usuario getOperador() { return operador; }
    public StatusCaixa getStatus() { return status; }
    public BigDecimal getFundoTroco() { return fundoTroco; }
    public LocalDateTime getDataAbertura() { return dataAbertura; }
    public LocalDateTime getDataFechamento() { return dataFechamento; }
    public String getFechadoPor() { return fechadoPor; }
    public String getObservacaoFechamento() { return observacaoFechamento; }
    public BigDecimal getTotalEsperado() { return totalEsperado; }
    public BigDecimal getTotalContado() { return totalContado; }
    public BigDecimal getDiferenca() { return diferenca; }
    public List<MovimentoCaixa> getMovimentos() { return Collections.unmodifiableList(movimentos); }
    public List<ConferenciaCaixa> getConferencias() { return Collections.unmodifiableList(conferencias); }
}
