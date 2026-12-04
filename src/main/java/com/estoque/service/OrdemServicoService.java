package com.estoque.service;

import com.estoque.dto.ItemOrdemServicoRequest;
import com.estoque.dto.OrdemServicoRequest;
import com.estoque.dto.OrdemServicoResponse;
import com.estoque.dto.OrdemServicoResumo;
import com.estoque.exception.BusinessException;
import com.estoque.exception.CampoInvalidoException;
import com.estoque.exception.EstoqueInsuficienteException;
import com.estoque.exception.NotFoundException;
import com.estoque.model.AcaoAuditada;
import com.estoque.model.Cliente;
import com.estoque.model.ItemOrdemServico;
import com.estoque.model.OrdemServico;
import com.estoque.model.OrdemServico.NovoItem;
import com.estoque.model.OrigemMovimentacao;
import com.estoque.model.Perfil;
import com.estoque.model.Produto;
import com.estoque.model.StatusOrdemServico;
import com.estoque.model.TipoMovimentacao;
import com.estoque.repository.ClienteRepository;
import com.estoque.repository.OrdemServicoRepository;
import com.estoque.repository.ProdutoRepository;
import com.estoque.security.UsuarioLogado;
import com.estoque.util.Dinheiro;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import com.estoque.util.Like;
import com.estoque.util.Formato;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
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
    private final ClienteRepository clientes;

    public OrdemServicoService(OrdemServicoRepository ordens, ProdutoRepository produtos, EstoqueService estoque,
                               AuditoriaService auditoria, ClienteRepository clientes) {
        this.ordens = ordens;
        this.produtos = produtos;
        this.estoque = estoque;
        this.auditoria = auditoria;
        this.clientes = clientes;
    }

    /** Filtros da lista; todos opcionais. {@code de} e {@code ate} são dias inteiros da abertura. */
    public record Filtro(StatusOrdemServico status, String q, LocalDate de, LocalDate ate, Long clienteId) {
    }

    private static final LocalDateTime SEM_INICIO = LocalDateTime.of(1970, 1, 1, 0, 0);
    private static final LocalDateTime SEM_FIM = LocalDateTime.of(9999, 1, 1, 0, 0);

    @Transactional
    public OrdemServicoResponse criar(OrdemServicoRequest req) {
        Cliente cliente = resolverCliente(req, null);
        OrdemServico os = ordens.save(OrdemServico.abrir(cliente == null ? null : cliente.getId(),
                cliente == null ? req.cliente() : cliente.getNome(), req.descricaoProblema(),
                req.valorMaoDeObra(), resolverItens(req.itens(), Map.of())));
        auditarPrecosManuais(os, Map.of());
        return OrdemServicoResponse.from(os);
    }

    @Transactional
    public OrdemServicoResponse atualizar(Long id, OrdemServicoRequest req) {
        travar(id);
        travarProdutos(req.itens()); // antes do detalhe: os produtos entram no contexto travados e atualizados
        OrdemServico os = obterDetalhe(id);
        Map<Long, BigDecimal> precosAnteriores = os.getItens().stream()
                .collect(Collectors.toMap(i -> i.getProduto().getId(), ItemOrdemServico::getPrecoUnitario));
        Cliente cliente = resolverCliente(req, os);
        os.atualizar(cliente == null ? null : cliente.getId(), cliente == null ? req.cliente() : cliente.getNome(),
                req.descricaoProblema(), req.valorMaoDeObra(), resolverItens(req.itens(), precosAnteriores));
        auditarPrecosManuais(os, precosAnteriores);
        return OrdemServicoResponse.from(os);
    }

    /**
     * Com {@code clienteId}, o cliente vem do cadastro e precisa estar ativo, a menos que já seja o
     * cliente desta OS (inativar o cliente não trava a edição da OS dele). Sem ele, o nome é obrigatório.
     */
    private Cliente resolverCliente(OrdemServicoRequest req, OrdemServico atual) {
        if (req.clienteId() == null) {
            if (req.cliente() == null || req.cliente().isBlank()) {
                throw new CampoInvalidoException("cliente", "Informe o cliente ou escolha um do cadastro");
            }
            return null;
        }
        Cliente c = clientes.findById(req.clienteId())
                .orElseThrow(() -> new NotFoundException("Cliente %d não encontrado".formatted(req.clienteId())));
        boolean jaEraDaOs = atual != null && c.getId().equals(atual.getClienteId());
        if (!c.isAtivo() && !jaEraDaOs) {
            throw new BusinessException("Cliente %s está inativo".formatted(c.getNome()));
        }
        return c;
    }

    @Transactional(readOnly = true)
    public OrdemServicoResponse buscar(Long id) {
        return OrdemServicoResponse.from(obterDetalhe(id));
    }

    @Transactional(readOnly = true)
    public Page<OrdemServicoResumo> listar(Filtro f, Pageable pageable) {
        if (f.de() != null && f.ate() != null && f.de().isAfter(f.ate())) {
            throw new CampoInvalidoException("de", "A data inicial deve ser anterior ou igual à final");
        }
        String q = f.q() == null ? "" : f.q().trim();
        Long numero = q.matches("\\d{1,18}") ? Long.valueOf(q) : null;
        LocalDateTime inicio = f.de() == null ? SEM_INICIO : f.de().atStartOfDay();
        LocalDateTime fim = f.ate() == null ? SEM_FIM : f.ate().plusDays(1).atStartOfDay();
        String padrao = Like.literal(q);
        return ordens.buscar(inicio, fim, f.status(), f.clienteId(), padrao, numero, pageable)
                .map(OrdemServicoResumo::from);
    }

    @Transactional
    public OrdemServicoResponse iniciar(Long id) {
        travar(id);
        OrdemServico os = obterDetalhe(id);
        os.iniciar();
        return OrdemServicoResponse.from(os);
    }

    @Transactional
    public OrdemServicoResponse aguardarPecas(Long id) {
        travar(id);
        OrdemServico os = obterDetalhe(id);
        os.aguardarPecas();
        return OrdemServicoResponse.from(os);
    }

    /** Estoque nunca foi consumido antes da finalização, então cancelar não precisa de estorno. */
    @Transactional
    public OrdemServicoResponse cancelar(Long id) {
        travar(id);
        OrdemServico os = obterDetalhe(id);
        StatusOrdemServico anterior = os.getStatus();
        os.cancelar();
        auditoria.registrar(AcaoAuditada.CANCELAMENTO_OS, ENTIDADE, id, "status", anterior, os.getStatus(),
                "OS #%d - %s".formatted(id, os.getCliente()));
        return OrdemServicoResponse.from(os);
    }

    /**
     * Tudo ou nada, numa transação:
     * 1) trava a OS: nenhuma edição muda os itens daqui em diante (AUDITORIA #3);
     * 2) trava os produtos (ordem de id) ANTES de ler os itens — assim o saldo lido já é o definitivo;
     * 3) valida a transição de status;
     * 4) confere o estoque de TODOS os itens e lista o que falta;
     * 5) baixa o estoque (grava as movimentações) e encerra a OS.
     * Qualquer exceção desfaz tudo.
     */
    @Transactional
    public OrdemServicoResponse finalizar(Long id, String solucao) {
        travar(id);
        List<Long> produtoIds = ordens.findProdutoIdsByOrdemServicoId(id);
        if (!produtoIds.isEmpty()) {
            produtos.findAllByIdForUpdate(produtoIds); // entram no contexto já travados e atualizados
        }

        OrdemServico os = obterDetalhe(id);
        os.finalizar(solucao);

        List<EstoqueInsuficienteException.Falta> faltas = os.getItens().stream()
                .filter(i -> i.getQuantidade().compareTo(i.getProduto().getQuantidadeEstoque()) > 0)
                .map(i -> EstoqueInsuficienteException.Falta.de(i.getProduto(), i.getQuantidade()))
                .toList();
        if (!faltas.isEmpty()) {
            throw new EstoqueInsuficienteException("Estoque insuficiente para finalizar a OS %d: ".formatted(id), faltas);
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
                        "Produto %s (preço de venda %s)".formatted(p.getSku(), Formato.reais(p.getPrecoVenda())));
            }
        }
    }

    /**
     * Trava os produtos pedidos em ordem de id (pendência da etapa 7): a troca de unidade do produto, que
     * também trava a linha, não cruza com uma OS que está ganhando o item. Na mesma transação, travar de
     * novo não espera.
     */
    private List<Produto> travarProdutos(List<ItemOrdemServicoRequest> reqs) {
        if (reqs == null || reqs.isEmpty()) {
            return List.of();
        }
        Set<Long> ids = reqs.stream().map(ItemOrdemServicoRequest::produtoId).collect(Collectors.toSet());
        return produtos.findAllByIdForUpdate(ids);
    }

    /** Trava a linha da OS (404 se não existe); os itens são lidos depois, por {@link #obterDetalhe}. */
    private void travar(Long id) {
        ordens.findByIdForUpdate(id).orElseThrow(() -> new NotFoundException("OS %d não encontrada".formatted(id)));
    }

    private OrdemServico obterDetalhe(Long id) {
        return ordens.findDetalheById(id)
                .orElseThrow(() -> new NotFoundException("OS %d não encontrada".formatted(id)));
    }

    /**
     * Resolve todos os produtos em UMA consulta e valida existência/atividade. Preço informado diferente
     * do cadastro e do que o item já tem na OS: só o ADMIN (AUDITORIA #13, mesma regra da venda).
     */
    private List<NovoItem> resolverItens(List<ItemOrdemServicoRequest> reqs, Map<Long, BigDecimal> precosAtuais) {
        if (reqs == null || reqs.isEmpty()) {
            return List.of();
        }
        Map<Long, Produto> porId = travarProdutos(reqs).stream()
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
            if (r.precoUnitario() != null && !UsuarioLogado.possui(Perfil.ADMIN)) {
                BigDecimal preco = Dinheiro.de(r.precoUnitario());
                BigDecimal atual = precosAtuais.get(p.getId());
                boolean manual = preco.compareTo(p.getPrecoVenda()) != 0
                        && (atual == null || preco.compareTo(atual) != 0);
                if (manual) {
                    throw new BusinessException("Só o ADMIN altera o preço da peça (produto %s)".formatted(p.getSku()));
                }
            }
            itens.add(new NovoItem(p, r.quantidade(), r.precoUnitario()));
        }
        return itens;
    }
}
