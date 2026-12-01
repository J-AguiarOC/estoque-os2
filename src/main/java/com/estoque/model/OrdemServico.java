package com.estoque.model;

import com.estoque.exception.BusinessException;
import com.estoque.util.Dinheiro;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * O estoque só é consumido na FINALIZAÇÃO (feita pelo OrdemServicoService, numa única transação).
 * Por isso cancelar uma OS nunca exige estorno.
 */
@Entity
@Table(name = "ordens_servico")
public class OrdemServico {

    /** Item pedido para a OS, já com o produto resolvido e o preço definido. */
    public record NovoItem(Produto produto, BigDecimal quantidade, BigDecimal precoUnitario) {
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String cliente;

    @Column(length = 500)
    private String descricaoProblema;

    @Column(length = 500)
    private String solucao;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatusOrdemServico status;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal valorMaoDeObra;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal valorTotal;

    @Column(nullable = false, updatable = false)
    private LocalDateTime dataAbertura;

    private LocalDateTime dataFechamento;

    @Version
    private Long version;

    @OneToMany(mappedBy = "ordemServico", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ItemOrdemServico> itens = new ArrayList<>();

    protected OrdemServico() {
    }

    public static OrdemServico abrir(String cliente, String descricaoProblema,
                                     BigDecimal valorMaoDeObra, List<NovoItem> novosItens) {
        OrdemServico os = new OrdemServico();
        os.status = StatusOrdemServico.ABERTA;
        os.dataAbertura = LocalDateTime.now();
        os.preencher(cliente, descricaoProblema, valorMaoDeObra, novosItens);
        return os;
    }

    public void atualizar(String cliente, String descricaoProblema,
                          BigDecimal valorMaoDeObra, List<NovoItem> novosItens) {
        if (status.isEncerrada()) {
            throw new BusinessException("OS %d está %s e não pode ser alterada".formatted(id, status));
        }
        preencher(cliente, descricaoProblema, valorMaoDeObra, novosItens);
    }

    public void iniciar() {
        transitar(StatusOrdemServico.EM_ANDAMENTO);
    }

    public void aguardarPecas() {
        transitar(StatusOrdemServico.AGUARDANDO_PECAS);
    }

    public void finalizar(String solucao) {
        transitar(StatusOrdemServico.FINALIZADA);
        if (solucao != null && !solucao.isBlank()) {
            this.solucao = solucao.trim();
        }
        this.dataFechamento = LocalDateTime.now();
    }

    public void cancelar() {
        transitar(StatusOrdemServico.CANCELADA);
        this.dataFechamento = LocalDateTime.now();
    }

    private void transitar(StatusOrdemServico destino) {
        if (!status.podeIrPara(destino)) {
            throw new BusinessException("OS %d: transição inválida de %s para %s".formatted(id, status, destino));
        }
        this.status = destino;
    }

    private void preencher(String cliente, String descricaoProblema,
                           BigDecimal valorMaoDeObra, List<NovoItem> novosItens) {
        this.cliente = cliente.trim();
        this.descricaoProblema = descricaoProblema;
        this.valorMaoDeObra = Dinheiro.de(valorMaoDeObra);
        substituirItens(novosItens == null ? List.of() : novosItens);
        this.valorTotal = itens.stream()
                .map(ItemOrdemServico::getSubtotal)
                .reduce(this.valorMaoDeObra, BigDecimal::add);
    }

    /**
     * Sincroniza os itens atuais com a lista desejada (atualiza, adiciona e remove).
     * Itens do mesmo produto são atualizados no lugar — evita violar a unique
     * (os, produto), já que o Hibernate faz INSERT antes de DELETE no flush.
     */
    private void substituirItens(List<NovoItem> novos) {
        Set<Long> desejados = new HashSet<>();
        for (NovoItem n : novos) {
            if (!desejados.add(n.produto().getId())) {
                throw new BusinessException("Produto repetido na OS: " + n.produto().getSku());
            }
        }
        itens.removeIf(i -> !desejados.contains(i.getProduto().getId()));
        Map<Long, ItemOrdemServico> existentes = itens.stream()
                .collect(Collectors.toMap(i -> i.getProduto().getId(), Function.identity()));
        for (NovoItem n : novos) {
            ItemOrdemServico existente = existentes.get(n.produto().getId());
            if (existente != null) {
                existente.atualizar(n.quantidade(), n.precoUnitario());
            } else {
                itens.add(new ItemOrdemServico(this, n.produto(), n.quantidade(), n.precoUnitario()));
            }
        }
    }

    public Long getId() { return id; }
    public String getCliente() { return cliente; }
    public String getDescricaoProblema() { return descricaoProblema; }
    public String getSolucao() { return solucao; }
    public StatusOrdemServico getStatus() { return status; }
    public BigDecimal getValorMaoDeObra() { return valorMaoDeObra; }
    public BigDecimal getValorTotal() { return valorTotal; }
    public LocalDateTime getDataAbertura() { return dataAbertura; }
    public LocalDateTime getDataFechamento() { return dataFechamento; }
    public List<ItemOrdemServico> getItens() { return Collections.unmodifiableList(itens); }
}
