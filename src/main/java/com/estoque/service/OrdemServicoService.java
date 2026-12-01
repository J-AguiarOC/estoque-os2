package com.estoque.service;

import com.estoque.dto.ItemOrdemServicoRequest;
import com.estoque.dto.OrdemServicoRequest;
import com.estoque.dto.OrdemServicoResponse;
import com.estoque.dto.OrdemServicoResumo;
import com.estoque.exception.BusinessException;
import com.estoque.exception.NotFoundException;
import com.estoque.model.AcaoAuditada;
import com.estoque.model.ItemOrdemServico;
import com.estoque.model.OrdemServico;
import com.estoque.model.OrdemServico.NovoItem;
import com.estoque.model.OrigemMovimentacao;
import com.estoque.model.Produto;
import com.estoque.model.StatusOrdemServico;
import com.estoque.model.TipoMovimentacao;
import com.estoque.repository.OrdemServicoRepository;
import com.estoque.repository.ProdutoRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class OrdemServicoService {

    private static final String ENTIDADE = "ORDEM_SERVICO";

    private final OrdemServicoRepository ordens;
    private final ProdutoRepository produtos;
    private final EstoqueService estoque;
    private final AuditoriaService auditoria;

    public OrdemServicoService(OrdemServicoRepository ordens, ProdutoRepository produtos, EstoqueService estoque,
                               AuditoriaService auditoria) {
        this.ordens = ordens;
        this.produtos = produtos;
        this.estoque = estoque;
        this.auditoria = auditoria;
    }

    @Transactional
    public OrdemServicoResponse criar(OrdemServicoRequest req) {
        OrdemServico os = ordens.save(OrdemServico.abrir(req.cliente(), req.descricaoProblema(),
                req.valorMaoDeObra(), resolverItens(req.itens())));
        auditarPrecosManuais(os, Map.of());
        return OrdemServicoResponse.from(os);
    }

    @Transactional
    public OrdemServicoResponse atualizar(Long id, OrdemServicoRequest req) {
        OrdemServico os = obterDetalhe(id);
        Map<Long, BigDecimal> precosAnteriores = os.getItens().stream()
                .collect(Collectors.toMap(i -> i.getProduto().getId(), ItemOrdemServico::getPrecoUnitario));
        os.atualizar(req.cliente(), req.descricaoProblema(), req.valorMaoDeObra(), resolverItens(req.itens()));
        auditarPrecosManuais(os, precosAnteriores);
        return OrdemServicoResponse.from(os);
    }

    @Transactional(readOnly = true)
    public OrdemServicoResponse buscar(Long id) {
        return OrdemServicoResponse.from(obterDetalhe(id));
    }

    @Transactional(readOnly = true)
    public Page<OrdemServicoResumo> listar(StatusOrdemServico status, Pageable pageable) {
        Page<OrdemServico> page = status == null ? ordens.findAll(pageable) : ordens.findByStatus(status, pageable);
        return page.map(OrdemServicoResumo::from);
    }

    @Transactional
    public OrdemServicoResponse iniciar(Long id) {
        OrdemServico os = obterDetalhe(id);
        os.iniciar();
        return OrdemServicoResponse.from(os);
    }

    @Transactional
    public OrdemServicoResponse aguardarPecas(Long id) {
        OrdemServico os = obterDetalhe(id);
        os.aguardarPecas();
        return OrdemServicoResponse.from(os);
    }

    /** Estoque nunca foi consumido antes da finalização, então cancelar não precisa de estorno. */
    @Transactional
    public OrdemServicoResponse cancelar(Long id) {
        OrdemServico os = obterDetalhe(id);
        StatusOrdemServico anterior = os.getStatus();
        os.cancelar();
        auditoria.registrar(AcaoAuditada.CANCELAMENTO_OS, ENTIDADE, id, "status", anterior, os.getStatus(),
                "OS #%d - %s".formatted(id, os.getCliente()));
        return OrdemServicoResponse.from(os);
    }

    /**
     * Tudo ou nada, numa transação:
     * 1) trava os produtos (ordem de id) ANTES de ler a OS — assim o saldo lido já é o definitivo;
     * 2) valida a transição de status;
     * 3) confere o estoque de TODOS os itens e lista o que falta;
     * 4) baixa o estoque (grava as movimentações) e encerra a OS.
     * Qualquer exceção desfaz tudo.
     */
    @Transactional
    public OrdemServicoResponse finalizar(Long id, String solucao) {
        List<Long> produtoIds = ordens.findProdutoIdsByOrdemServicoId(id);
        if (!produtoIds.isEmpty()) {
            produtos.findAllByIdForUpdate(produtoIds); // entram no contexto já travados e atualizados
        }

        OrdemServico os = obterDetalhe(id);
        os.finalizar(solucao);

        List<String> faltas = os.getItens().stream()
                .filter(i -> i.getQuantidade().compareTo(i.getProduto().getQuantidadeEstoque()) > 0)
                .map(i -> "%s - %s (disponível %s, necessário %s)".formatted(i.getProduto().getSku(),
                        i.getProduto().getNome(), i.getProduto().formatar(i.getProduto().getQuantidadeEstoque()),
                        i.getProduto().formatar(i.getQuantidade())))
                .toList();
        if (!faltas.isEmpty()) {
            throw new BusinessException("Estoque insuficiente para finalizar a OS %d: %s"
                    .formatted(id, String.join("; ", faltas)));
        }

        for (ItemOrdemServico item : os.getItens()) {
            estoque.aplicar(item.getProduto(), TipoMovimentacao.SAIDA, item.getQuantidade(),
                    item.getPrecoUnitario(), OrigemMovimentacao.ORDEM_SERVICO, id,
                    "Baixa automática - OS #" + id);
        }
        return OrdemServicoResponse.from(os);
    }

    /**
     * Registra itens com preço diferente do preço de venda do cadastro, mas só quando o preço é novo
     * para aquele item (reenviar a OS sem mudar nada não gera registro).
     */
    private void auditarPrecosManuais(OrdemServico os, Map<Long, BigDecimal> precosAnteriores) {
        for (ItemOrdemServico item : os.getItens()) {
            Produto p = item.getProduto();
            BigDecimal preco = item.getPrecoUnitario();
            BigDecimal anterior = precosAnteriores.get(p.getId());
            boolean manual = preco.compareTo(p.getPrecoVenda()) != 0;
            boolean mudou = anterior == null || preco.compareTo(anterior) != 0;
            if (manual && mudou) {
                auditoria.registrar(AcaoAuditada.PRECO_MANUAL_ITEM_OS, ENTIDADE, os.getId(), "precoUnitario",
                        anterior != null ? anterior : p.getPrecoVenda(), preco,
                        "Produto %s (preço de venda %s)".formatted(p.getSku(), p.getPrecoVenda().toPlainString()));
            }
        }
    }

    private OrdemServico obterDetalhe(Long id) {
        return ordens.findDetalheById(id)
                .orElseThrow(() -> new NotFoundException("OS %d não encontrada".formatted(id)));
    }

    /** Resolve todos os produtos em UMA consulta e valida existência/atividade. */
    private List<NovoItem> resolverItens(List<ItemOrdemServicoRequest> reqs) {
        if (reqs == null || reqs.isEmpty()) {
            return List.of();
        }
        Set<Long> ids = reqs.stream().map(ItemOrdemServicoRequest::produtoId).collect(Collectors.toSet());
        Map<Long, Produto> porId = produtos.findAllById(ids).stream()
                .collect(Collectors.toMap(Produto::getId, Function.identity()));

        List<NovoItem> itens = new ArrayList<>(reqs.size());
        for (ItemOrdemServicoRequest r : reqs) {
            Produto p = porId.get(r.produtoId());
            if (p == null) {
                throw new NotFoundException("Produto %d não encontrado".formatted(r.produtoId()));
            }
            if (!p.isAtivo()) {
                throw new BusinessException("Produto %s está inativo".formatted(p.getSku()));
            }
            itens.add(new NovoItem(p, r.quantidade(),
                    r.precoUnitario() != null ? r.precoUnitario() : p.getPrecoVenda()));
        }
        return itens;
    }
}
