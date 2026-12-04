package com.estoque.model;

import com.estoque.exception.BusinessException;
import com.estoque.util.Dinheiro;
import com.estoque.util.Rateio;
import com.estoque.util.Formato;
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
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Venda de balcão concluída. Regras de valor (o estoque e as permissões ficam no VendaService):
 * <ul>
 *   <li>só em caixa aberto; ao menos um item; produto ativo; quantidade conforme a unidade;</li>
 *   <li>subtotal do item = preço x quantidade (2 casas); desconto do item até o subtotal do item;</li>
 *   <li>desconto da venda até o que sobra depois dos descontos dos itens; total &gt; 0;</li>
 *   <li>a soma dos pagamentos cobre o total; troco só sai do dinheiro (PIX e cartão não passam do total).</li>
 * </ul>
 * Preços, descontos, SKU e nome ficam gravados: mudar o cadastro depois não altera a venda.
 * <p>
 * Cancelamento e devolução (só ADMIN, no serviço) nunca apagam a venda: geram uma {@link Devolucao} com
 * o que voltou e quanto voltou ao cliente. O valor devolvido é o líquido do item, incluindo a parte dele
 * no desconto da venda; a última unidade de um item leva o que falta, e assim tudo fecha com o total.
 */
@Entity
@Table(name = "vendas")
public class Venda {

    /** Item pedido, já com o produto travado e o preço decidido (tabela ou manual autorizado). */
    public record NovoItem(Produto produto, BigDecimal quantidade, BigDecimal precoUnitario, BigDecimal desconto) {
    }

    /** Pagamento informado pelo operador; no dinheiro, {@code valor} é o que o cliente entregou. */
    public record NovoPagamento(FormaPagamento forma, BigDecimal valor) {
    }

    /** Como o dinheiro volta ao cliente numa devolução. */
    public record NovoReembolso(FormaPagamento forma, BigDecimal valor) {
    }

    private static final BigDecimal CEM = new BigDecimal("100");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private Long numero;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "caixa_id", nullable = false, updatable = false)
    private Caixa caixa;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "operador_id", nullable = false, updatable = false)
    private Usuario operador;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private StatusVenda status;

    @Column(nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal subtotal;

    @Column(nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal descontoItens;

    @Column(nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal descontoVenda;

    @Column(nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal total;

    @Column(nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal troco;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal valorDevolvido = Dinheiro.ZERO;

    /** Cliente do cadastro (opcional, escopo 4.2) e o nome dele no momento da venda (retrato). */
    @Column(name = "cliente_id", updatable = false)
    private Long clienteId;

    @Column(name = "cliente_nome", length = 120, updatable = false)
    private String clienteNome;

    @Column(nullable = false, length = 64, updatable = false)
    private String chaveIdempotencia;

    @Column(nullable = false, length = 64, updatable = false)
    private String hashRequisicao;

    @Column(nullable = false, updatable = false)
    private LocalDateTime dataHora;

    @Version
    private Long version;

    @OneToMany(mappedBy = "venda", cascade = CascadeType.ALL)
    @OrderBy("id")
    private List<ItemVenda> itens = new ArrayList<>();

    @OneToMany(mappedBy = "venda", cascade = CascadeType.ALL)
    @OrderBy("id")
    private List<Pagamento> pagamentos = new ArrayList<>();

    @OneToMany(mappedBy = "venda", cascade = CascadeType.ALL)
    @OrderBy("id")
    private List<Devolucao> devolucoes = new ArrayList<>();

    protected Venda() {
    }

    /**
     * Maior valor que as colunas NUMERIC(14,2) guardam (AUDITORIA #40). Basta conferir o subtotal da venda:
     * subtotal de cada item, descontos e total são menores ou iguais a ele.
     */
    public static final BigDecimal VALOR_MAXIMO = new BigDecimal("999999999999.99");

    public static Venda registrar(Caixa caixa, Usuario operador, List<NovoItem> novosItens, BigDecimal descontoVenda,
                                  List<NovoPagamento> novosPagamentos, String chaveIdempotencia,
                                  String hashRequisicao) {
        if (!caixa.isAberto()) {
            throw new BusinessException("Caixa %d está fechado: abra o caixa antes de vender".formatted(caixa.getId()));
        }
        if (novosItens == null || novosItens.isEmpty()) {
            throw new BusinessException("A venda precisa de ao menos um item");
        }
        Venda v = new Venda();
        v.caixa = caixa;
        v.operador = operador;
        v.status = StatusVenda.CONCLUIDA;
        v.chaveIdempotencia = chaveIdempotencia;
        v.hashRequisicao = hashRequisicao;
        v.dataHora = LocalDateTime.now();

        BigDecimal subtotal = Dinheiro.ZERO;
        BigDecimal descontoItens = Dinheiro.ZERO;
        for (NovoItem n : novosItens) {
            ItemVenda item = new ItemVenda(v, n.produto(), n.quantidade(), n.precoUnitario(), n.desconto());
            v.itens.add(item);
            subtotal = subtotal.add(item.getSubtotal());
            descontoItens = descontoItens.add(item.getDesconto());
        }
        if (subtotal.compareTo(VALOR_MAXIMO) > 0) {
            throw new BusinessException("Valor da venda acima do máximo permitido (%s)"
                    .formatted(Formato.reais(VALOR_MAXIMO)));
        }
        BigDecimal desconto = Dinheiro.de(descontoVenda);
        BigDecimal aposItens = subtotal.subtract(descontoItens);
        if (desconto.signum() < 0) {
            throw new BusinessException("O desconto da venda não pode ser negativo");
        }
        if (desconto.compareTo(aposItens) > 0) {
            throw new BusinessException("Desconto da venda (%s) maior que o valor dos itens (%s)"
                    .formatted(Formato.reais(desconto), Formato.reais(aposItens)));
        }
        v.subtotal = subtotal;
        v.descontoItens = descontoItens;
        v.descontoVenda = desconto;
        v.total = aposItens.subtract(desconto);
        if (v.total.signum() <= 0) {
            throw new BusinessException("O total da venda precisa ser maior que zero");
        }
        v.receber(novosPagamentos);
        return v;
    }

    /**
     * Dinheiro aplicado = total - (PIX + cartões); o que o cliente entregou além disso é troco.
     * PIX e cartão não podem passar do total, e se já o cobrem não há o que pagar em dinheiro.
     */
    private void receber(List<NovoPagamento> novos) {
        if (novos == null || novos.isEmpty()) {
            throw new BusinessException("Informe ao menos uma forma de pagamento");
        }
        BigDecimal naoDinheiro = Dinheiro.ZERO;
        BigDecimal dinheiro = Dinheiro.ZERO;
        int pagamentosEmDinheiro = 0;
        for (NovoPagamento p : novos) {
            BigDecimal valor = Dinheiro.de(p.valor());
            if (valor.signum() <= 0) {
                throw new BusinessException("O valor de cada pagamento deve ser maior que zero");
            }
            if (p.forma() == FormaPagamento.DINHEIRO) {
                dinheiro = dinheiro.add(valor);
                pagamentosEmDinheiro++;
            } else {
                naoDinheiro = naoDinheiro.add(valor);
            }
        }
        if (pagamentosEmDinheiro > 1) {
            throw new BusinessException("Informe o dinheiro recebido em um único pagamento");
        }
        BigDecimal pago = naoDinheiro.add(dinheiro);
        if (pago.compareTo(total) < 0) {
            throw new BusinessException("Pagamento insuficiente: total %s, pago %s, faltam %s"
                    .formatted(Formato.reais(total), Formato.reais(pago), Formato.reais(total.subtract(pago))));
        }
        if (naoDinheiro.compareTo(total) > 0) {
            throw new BusinessException("PIX e cartão somam %s, mais que o total %s: troco só em dinheiro"
                    .formatted(Formato.reais(naoDinheiro), Formato.reais(total)));
        }
        BigDecimal dinheiroAplicado = total.subtract(naoDinheiro);
        if (pagamentosEmDinheiro == 1 && dinheiroAplicado.signum() == 0) {
            throw new BusinessException("PIX e cartão já cobrem o total: não informe pagamento em dinheiro");
        }
        this.troco = dinheiro.subtract(dinheiroAplicado);
        for (NovoPagamento p : novos) {
            BigDecimal recebido = Dinheiro.de(p.valor());
            BigDecimal aplicado = p.forma() == FormaPagamento.DINHEIRO ? dinheiroAplicado : recebido;
            pagamentos.add(new Pagamento(this, p.forma(), aplicado, recebido));
        }
    }

    /**
     * Cancela a venda devolvendo tudo o que ainda não voltou. Sem reembolsos informados, o dinheiro volta
     * nas mesmas formas em que foi pago (descontado o que já foi reembolsado).
     */
    public Devolucao cancelar(String motivo, String login, Caixa caixa, List<NovoReembolso> reembolsos) {
        exigirConcluida();
        Map<ItemVenda, BigDecimal> restantes = new LinkedHashMap<>();
        for (ItemVenda item : itens) {
            if (item.restante().signum() > 0) {
                restantes.put(item, item.restante());
            }
        }
        if (restantes.isEmpty()) {
            throw new BusinessException("Todos os itens da venda #%d já foram devolvidos".formatted(numero));
        }
        Devolucao d = registrarDevolucao(TipoDevolucao.CANCELAMENTO, restantes, motivo, login, caixa, reembolsos);
        this.status = StatusVenda.CANCELADA;
        return d;
    }

    /**
     * Devolve parte dos itens. Sem reembolsos informados, o dinheiro volta na forma em que a venda foi paga;
     * venda paga em mais de uma forma exige informar.
     */
    public Devolucao devolver(Map<ItemVenda, BigDecimal> quantidades, String motivo, String login, Caixa caixa,
                              List<NovoReembolso> reembolsos) {
        exigirConcluida();
        if (quantidades == null || quantidades.isEmpty()) {
            throw new BusinessException("Informe os itens a devolver");
        }
        Map<ItemVenda, BigDecimal> validadas = new LinkedHashMap<>();
        for (Map.Entry<ItemVenda, BigDecimal> e : quantidades.entrySet()) {
            ItemVenda item = e.getKey();
            if (!itens.contains(item)) {
                throw new BusinessException("O item %s não pertence à venda #%d".formatted(item.getSku(), numero));
            }
            BigDecimal q = item.getProduto().validarQuantidade(e.getValue());
            if (q.compareTo(item.restante()) > 0) {
                throw new BusinessException("Devolução de %s do produto %s maior que o que resta para devolver (%s)"
                        .formatted(item.getProduto().formatar(q), item.getSku(),
                                item.getProduto().formatar(item.restante())));
            }
            validadas.put(item, q);
        }
        return registrarDevolucao(TipoDevolucao.DEVOLUCAO, validadas, motivo, login, caixa, reembolsos);
    }

    /** Calcula tudo, valida o reembolso e só então altera a venda (falha não deixa nada pela metade). */
    private Devolucao registrarDevolucao(TipoDevolucao tipo, Map<ItemVenda, BigDecimal> quantidades, String motivo,
                                         String login, Caixa caixa, List<NovoReembolso> pedidos) {
        if (motivo == null || motivo.isBlank()) {
            throw new BusinessException("Informe o motivo");
        }
        if (!caixa.isAberto()) {
            throw new BusinessException("O caixa %d está fechado: o reembolso precisa de um caixa aberto"
                    .formatted(caixa.getId()));
        }
        Map<ItemVenda, BigDecimal> liquidos = liquidosPorItem();
        Map<ItemVenda, BigDecimal> valores = new LinkedHashMap<>();
        BigDecimal valor = Dinheiro.ZERO;
        for (Map.Entry<ItemVenda, BigDecimal> e : quantidades.entrySet()) {
            ItemVenda item = e.getKey();
            BigDecimal q = e.getValue();
            BigDecimal aindaNaoDevolvido = liquidos.get(item).subtract(item.getValorDevolvido());
            BigDecimal v = q.compareTo(item.restante()) == 0 ? aindaNaoDevolvido
                    : liquidos.get(item).multiply(q).divide(item.getQuantidade(), 2, RoundingMode.HALF_UP)
                            .min(aindaNaoDevolvido);
            valores.put(item, v);
            valor = valor.add(v);
        }
        List<NovoReembolso> reembolsos = definirReembolsos(tipo, valor, pedidos);

        Devolucao d = new Devolucao(this, caixa, tipo, motivo.trim(), login);
        for (Map.Entry<ItemVenda, BigDecimal> e : quantidades.entrySet()) {
            ItemVenda item = e.getKey();
            item.registrarDevolucao(e.getValue(), valores.get(item));
            d.adicionarItem(item, e.getValue(), valores.get(item));
        }
        reembolsos.forEach(r -> d.adicionarReembolso(r.forma(), Dinheiro.de(r.valor())));
        this.valorDevolvido = valorDevolvido.add(valor);
        devolucoes.add(d);
        return d;
    }

    /**
     * Reembolsos somam exatamente o valor devolvido, e nenhuma forma devolve mais do que foi paga nela
     * (descontado o que já voltou). Sem pedido: cancelamento espelha o que resta de cada forma; devolução
     * usa a forma única da venda.
     */
    private List<NovoReembolso> definirReembolsos(TipoDevolucao tipo, BigDecimal valor, List<NovoReembolso> pedidos) {
        Map<FormaPagamento, BigDecimal> disponivel = new EnumMap<>(FormaPagamento.class);
        for (Pagamento p : pagamentos) {
            disponivel.merge(p.getForma(), p.getValor(), BigDecimal::add);
        }
        for (Devolucao d : devolucoes) {
            for (Reembolso r : d.getReembolsos()) {
                disponivel.merge(r.getForma(), r.getValor().negate(), BigDecimal::add);
            }
        }
        disponivel.values().removeIf(v -> v.signum() <= 0);

        if (pedidos == null || pedidos.isEmpty()) {
            if (valor.signum() == 0) {
                return List.of();
            }
            if (tipo == TipoDevolucao.CANCELAMENTO) {
                List<NovoReembolso> espelho = disponivel.entrySet().stream()
                        .map(e -> new NovoReembolso(e.getKey(), e.getValue())).toList();
                BigDecimal soma = espelho.stream().map(NovoReembolso::valor).reduce(Dinheiro.ZERO, BigDecimal::add);
                if (soma.compareTo(valor) == 0) {
                    return espelho;
                }
            } else if (disponivel.size() == 1) {
                return List.of(new NovoReembolso(disponivel.keySet().iterator().next(), valor));
            }
            throw new BusinessException("Informe como o valor de %s volta ao cliente (reembolsos por forma de pagamento)"
                    .formatted(Formato.reais(valor)));
        }

        Map<FormaPagamento, BigDecimal> pedidoPorForma = new EnumMap<>(FormaPagamento.class);
        BigDecimal soma = Dinheiro.ZERO;
        for (NovoReembolso r : pedidos) {
            BigDecimal v = Dinheiro.de(r.valor());
            if (v.signum() <= 0) {
                throw new BusinessException("O valor de cada reembolso deve ser maior que zero");
            }
            pedidoPorForma.merge(r.forma(), v, BigDecimal::add);
            soma = soma.add(v);
        }
        if (soma.compareTo(valor) != 0) {
            throw new BusinessException("Os reembolsos somam %s, mas o valor devolvido é %s"
                    .formatted(Formato.reais(soma), Formato.reais(valor)));
        }
        for (Map.Entry<FormaPagamento, BigDecimal> e : pedidoPorForma.entrySet()) {
            BigDecimal limite = disponivel.getOrDefault(e.getKey(), Dinheiro.ZERO);
            if (e.getValue().compareTo(limite) > 0) {
                throw new BusinessException("Reembolso em %s (%s) maior que o pago nessa forma e ainda não devolvido (%s)"
                        .formatted(e.getKey(), Formato.reais(e.getValue()), Formato.reais(limite)));
            }
        }
        return pedidos;
    }

    /**
     * Valor líquido de cada item: o total do item menos a parte dele no desconto da venda.
     * Rateio proporcional em centavos pelo maior resto: a soma dá exatamente o total da venda e nenhum
     * item recebe mais desconto do que vale.
     */
    public Map<ItemVenda, BigDecimal> liquidosPorItem() {
        List<BigDecimal> partes = Rateio.proporcional(descontoVenda, itens.stream().map(ItemVenda::getTotal).toList());
        Map<ItemVenda, BigDecimal> liquidos = new LinkedHashMap<>();
        for (int k = 0; k < itens.size(); k++) {
            liquidos.put(itens.get(k), itens.get(k).getTotal().subtract(partes.get(k)));
        }
        return liquidos;
    }

    private void exigirConcluida() {
        if (status != StatusVenda.CONCLUIDA) {
            throw new BusinessException("Venda #%d está %s".formatted(numero, status));
        }
    }

    /** Desconto total (itens + venda) em % do subtotal bruto, com 2 casas. */
    public BigDecimal percentualDesconto() {
        return getDescontoTotal().multiply(CEM).divide(subtotal, 2, RoundingMode.HALF_UP);
    }

    /** Comparação exata (sem arredondar o percentual): desconto x 100 &gt; limite x subtotal. */
    public boolean descontoExcede(BigDecimal limitePercentual) {
        return getDescontoTotal().multiply(CEM).compareTo(limitePercentual.multiply(subtotal)) > 0;
    }

    /** Recebe o número sequencial uma única vez, depois de todas as validações. */
    public void numerar(long numero) {
        if (this.numero != null) {
            throw new IllegalStateException("Venda já numerada: " + this.numero);
        }
        this.numero = numero;
    }

    public BigDecimal getDescontoTotal() {
        return descontoItens.add(descontoVenda);
    }

    public Long getId() { return id; }
    public Long getNumero() { return numero; }
    public Caixa getCaixa() { return caixa; }
    public Usuario getOperador() { return operador; }
    public StatusVenda getStatus() { return status; }
    public BigDecimal getSubtotal() { return subtotal; }
    public BigDecimal getDescontoItens() { return descontoItens; }
    public BigDecimal getDescontoVenda() { return descontoVenda; }
    public BigDecimal getTotal() { return total; }
    public BigDecimal getTroco() { return troco; }
    public BigDecimal getValorDevolvido() { return valorDevolvido; }
    public String getChaveIdempotencia() { return chaveIdempotencia; }
    public Long getClienteId() { return clienteId; }
    public String getClienteNome() { return clienteNome; }

    /** Antes de gravar: o cliente (já conferido como ativo pelo serviço) e o nome dele agora. */
    public void identificarCliente(Long id, String nome) {
        if (this.id != null) {
            throw new IllegalStateException("O cliente é informado antes de gravar a venda");
        }
        this.clienteId = id;
        this.clienteNome = nome;
    }
    public String getHashRequisicao() { return hashRequisicao; }
    public LocalDateTime getDataHora() { return dataHora; }
    public List<ItemVenda> getItens() { return Collections.unmodifiableList(itens); }
    public List<Pagamento> getPagamentos() { return Collections.unmodifiableList(pagamentos); }
    public List<Devolucao> getDevolucoes() { return Collections.unmodifiableList(devolucoes); }
}
