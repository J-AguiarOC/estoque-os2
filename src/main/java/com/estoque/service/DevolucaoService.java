package com.estoque.service;

import com.estoque.dto.CancelamentoVendaRequest;
import com.estoque.dto.DevolucaoVendaRequest;
import com.estoque.dto.ReembolsoRequest;
import com.estoque.dto.VendaResponse;
import com.estoque.exception.BusinessException;
import com.estoque.exception.CampoInvalidoException;
import com.estoque.exception.NotFoundException;
import com.estoque.model.AcaoAuditada;
import com.estoque.model.Caixa;
import com.estoque.model.Devolucao;
import com.estoque.model.FormaPagamento;
import com.estoque.model.ItemDevolucao;
import com.estoque.model.ItemVenda;
import com.estoque.model.OrigemMovimentacao;
import com.estoque.model.StatusVenda;
import com.estoque.model.TipoMovimentacao;
import com.estoque.model.Usuario;
import com.estoque.model.Venda;
import com.estoque.repository.CaixaRepository;
import com.estoque.repository.ProdutoRepository;
import com.estoque.repository.UsuarioRepository;
import com.estoque.repository.VendaRepository;
import com.estoque.security.UsuarioLogado;
import com.estoque.util.Dinheiro;
import com.estoque.util.Formato;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Cancelamento total e devolução parcial de venda. Só o ADMIN chega aqui (SecurityConfig).
 * Tudo numa transação: itens voltam ao estoque por ENTRADA ligada à venda, o reembolso sai de um caixa
 * aberto e a ação vai para a auditoria. A venda original nunca é apagada.
 * <p>
 * Ordem das travas: caixa do reembolso → venda → produtos (id). A venda nova trava caixa → produtos e
 * nunca trava uma venda existente; o fechamento trava só o caixa. Sem ciclo, sem deadlock.
 */
@Service
public class DevolucaoService {

    private static final String ENTIDADE = "VENDA";

    private final VendaRepository vendas;
    private final CaixaRepository caixas;
    private final ProdutoRepository produtos;
    private final UsuarioRepository usuarios;
    private final CaixaService caixaService;
    private final EstoqueService estoque;
    private final AuditoriaService auditoria;

    public DevolucaoService(VendaRepository vendas, CaixaRepository caixas, ProdutoRepository produtos,
                            UsuarioRepository usuarios, CaixaService caixaService, EstoqueService estoque,
                            AuditoriaService auditoria) {
        this.vendas = vendas;
        this.caixas = caixas;
        this.produtos = produtos;
        this.usuarios = usuarios;
        this.caixaService = caixaService;
        this.estoque = estoque;
        this.auditoria = auditoria;
    }

    @Transactional
    public VendaResponse cancelar(Long vendaId, CancelamentoVendaRequest req) {
        List<Venda.NovoReembolso> reembolsos = reembolsos(req.reembolsos());
        return executar(vendaId, (venda, caixa) ->
                venda.cancelar(req.motivo(), UsuarioLogado.login(), caixa, reembolsos));
    }

    @Transactional
    public VendaResponse devolver(Long vendaId, DevolucaoVendaRequest req) {
        Set<Long> vistos = new HashSet<>();
        for (DevolucaoVendaRequest.Item i : req.itens()) {
            if (!vistos.add(i.produtoId())) {
                throw new CampoInvalidoException("itens",
                        "Produto %d repetido: informe a quantidade total num único item".formatted(i.produtoId()));
            }
        }
        List<Venda.NovoReembolso> reembolsos = reembolsos(req.reembolsos());
        return executar(vendaId, (venda, caixa) -> {
            Map<Long, ItemVenda> porProduto = venda.getItens().stream()
                    .collect(Collectors.toMap(i -> i.getProduto().getId(), Function.identity()));
            Map<ItemVenda, BigDecimal> quantidades = new LinkedHashMap<>();
            for (DevolucaoVendaRequest.Item i : req.itens()) {
                ItemVenda item = porProduto.get(i.produtoId());
                if (item == null) {
                    throw new BusinessException("O produto %d não está na venda #%d"
                            .formatted(i.produtoId(), venda.getNumero()));
                }
                quantidades.put(item, i.quantidade());
            }
            return venda.devolver(quantidades, req.motivo(), UsuarioLogado.login(), caixa, reembolsos);
        });
    }

    private interface Acao {
        Devolucao aplicar(Venda venda, Caixa caixa);
    }

    private VendaResponse executar(Long vendaId, Acao acao) {
        Long caixaDaVenda = vendas.findCaixaIdById(vendaId)
                .orElseThrow(() -> new NotFoundException("Venda %d não encontrada".formatted(vendaId)));
        Caixa caixa = travarCaixaDoReembolso(caixaDaVenda);
        Venda venda = vendas.findByIdForUpdate(vendaId)
                .orElseThrow(() -> new NotFoundException("Venda %d não encontrada".formatted(vendaId)));
        List<Long> produtoIds = vendas.findProdutoIdsByVendaId(vendaId);
        produtos.findAllByIdForUpdate(produtoIds); // entram no contexto já travados, antes dos itens da venda

        // dinheiro na gaveta ANTES da devolução (a consulta não pode enxergar o reembolso novo)
        BigDecimal dinheiroNaGaveta = caixa.dinheiroEsperado(
                caixaService.recebidoPorForma(caixa.getId()).getOrDefault(FormaPagamento.DINHEIRO, Dinheiro.ZERO));
        StatusVenda statusAnterior = venda.getStatus();
        BigDecimal devolvidoAntes = venda.getValorDevolvido();

        Devolucao devolucao = acao.aplicar(venda, caixa);

        BigDecimal emDinheiro = devolucao.reembolsadoEm(FormaPagamento.DINHEIRO);
        if (emDinheiro.compareTo(dinheiroNaGaveta) > 0) {
            throw new BusinessException("Dinheiro insuficiente no caixa %d para reembolsar %s em dinheiro"
                    .formatted(caixa.getId(), Formato.reais(emDinheiro)));
        }
        String observacao = limitar("Devolução da venda #%d: %s".formatted(venda.getNumero(), devolucao.getMotivo()));
        for (ItemDevolucao item : devolucao.getItens()) {
            ItemVenda vendido = item.getItemVenda();
            estoque.aplicar(vendido.getProduto(), TipoMovimentacao.ENTRADA, item.getQuantidade(),
                    vendido.getPrecoUnitario(), OrigemMovimentacao.VENDA, venda.getId(), observacao);
        }
        auditar(venda, devolucao, statusAnterior, devolvidoAntes);
        vendas.flush();
        return VendaResponse.from(venda);
    }

    /**
     * O reembolso sai do caixa da venda, se ele ainda estiver aberto (o cliente está no balcão dele);
     * senão, do caixa aberto de quem estorna. Sem caixa aberto, não há de onde tirar o dinheiro.
     */
    private Caixa travarCaixaDoReembolso(Long caixaDaVenda) {
        return caixas.findByIdForUpdate(caixaDaVenda).filter(Caixa::isAberto)
                .or(() -> caixas.findIdAbertoDoOperador(usuarioLogado().getId())
                        .flatMap(caixas::findByIdForUpdate).filter(Caixa::isAberto))
                .orElseThrow(() -> new BusinessException(
                        "O caixa da venda está fechado e você não tem caixa aberto: abra um caixa para registrar o reembolso"));
    }

    private void auditar(Venda venda, Devolucao d, StatusVenda statusAnterior, BigDecimal devolvidoAntes) {
        String itens = d.getItens().stream()
                .map(i -> i.getItemVenda().getSku() + " x " + Formato.quantidade(i.getQuantidade(), i.getItemVenda().getUnidade()))
                .collect(Collectors.joining(", "));
        String detalhe = limitar("Venda #%d - devolvido %s (%s) - motivo: %s".formatted(venda.getNumero(),
                Formato.reais(d.getValor()), itens, d.getMotivo()));
        if (venda.getStatus() != statusAnterior) {
            auditoria.registrar(AcaoAuditada.CANCELAMENTO_VENDA, ENTIDADE, venda.getId(), "status",
                    statusAnterior, venda.getStatus(), detalhe);
        } else {
            auditoria.registrar(AcaoAuditada.DEVOLUCAO_VENDA, ENTIDADE, venda.getId(), "valorDevolvido",
                    devolvidoAntes, venda.getValorDevolvido(), detalhe);
        }
    }

    /** Forma repetida no pedido é erro de formato (400). */
    private static List<Venda.NovoReembolso> reembolsos(List<ReembolsoRequest> pedidos) {
        if (pedidos == null) {
            return List.of();
        }
        Set<FormaPagamento> vistas = EnumSet.noneOf(FormaPagamento.class);
        for (ReembolsoRequest r : pedidos) {
            if (!vistas.add(r.forma())) {
                throw new CampoInvalidoException("reembolsos", "Forma de pagamento repetida: " + r.forma());
            }
        }
        return pedidos.stream().map(r -> new Venda.NovoReembolso(r.forma(), r.valor())).toList();
    }

    private static String limitar(String texto) {
        return texto.length() <= 255 ? texto : texto.substring(0, 252) + "...";
    }

    private Usuario usuarioLogado() {
        String login = UsuarioLogado.login();
        return usuarios.findByLogin(login)
                .orElseThrow(() -> new NotFoundException("Usuário %s não encontrado".formatted(login)));
    }
}
