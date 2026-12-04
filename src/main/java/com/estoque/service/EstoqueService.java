package com.estoque.service;

import com.estoque.dto.MovimentacaoRequest;
import com.estoque.dto.MovimentacaoResponse;
import com.estoque.exception.BusinessException;
import com.estoque.exception.NotFoundException;
import com.estoque.model.MovimentacaoEstoque;
import com.estoque.model.OrigemMovimentacao;
import com.estoque.model.Produto;
import com.estoque.model.TipoMovimentacao;
import com.estoque.repository.MovimentacaoRepository;
import com.estoque.repository.ProdutoRepository;
import com.estoque.security.UsuarioLogado;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

/** Único ponto do sistema que altera o saldo de estoque. */
@Service
public class EstoqueService {

    private final ProdutoRepository produtos;
    private final MovimentacaoRepository movimentacoes;
    private final EntityManager em;

    public EstoqueService(ProdutoRepository produtos, MovimentacaoRepository movimentacoes, EntityManager em) {
        this.produtos = produtos;
        this.movimentacoes = movimentacoes;
        this.em = em;
    }

    /** Movimentação manual: trava a linha do produto, valida a regra e grava o histórico. */
    @Transactional
    public MovimentacaoResponse registrar(Long produtoId, MovimentacaoRequest req) {
        Produto produto = produtos.findByIdForUpdate(produtoId)
                .orElseThrow(() -> new NotFoundException("Produto %d não encontrado".formatted(produtoId)));
        if (!produto.isAtivo()) {
            throw new BusinessException("Produto %s está inativo".formatted(produto.getSku()));
        }
        BigDecimal preco = req.precoUnitario() != null ? req.precoUnitario()
                : (req.tipo() == TipoMovimentacao.ENTRADA ? produto.getPrecoCusto() : produto.getPrecoVenda());
        MovimentacaoEstoque mov = aplicar(produto, req.tipo(), req.quantidade(), preco,
                OrigemMovimentacao.MANUAL, null, req.observacao());
        return MovimentacaoResponse.from(mov);
    }

    /**
     * Aplica o movimento em um produto que JÁ foi lido com lock na transação corrente
     * (MANDATORY impede chamadas sem transação, quando chamado por outro serviço). Produto lido sem
     * {@code FOR UPDATE} é recusado com IllegalStateException: é erro de programação (AUDITORIA #18).
     * A movimentação guarda o login de quem está logado (nulo em rotina interna, AUDITORIA #21).
     *
     * @param referenciaId a OS ou a venda que originou o movimento (nulo se MANUAL)
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public MovimentacaoEstoque aplicar(Produto produto, TipoMovimentacao tipo, BigDecimal quantidade,
                                       BigDecimal precoUnitario, OrigemMovimentacao origem,
                                       Long referenciaId, String observacao) {
        if (em.getLockMode(produto) != LockModeType.PESSIMISTIC_WRITE) {
            throw new IllegalStateException("Produto %s não está travado (FOR UPDATE) nesta transação"
                    .formatted(produto.getSku()));
        }
        if (tipo == TipoMovimentacao.SAIDA) {
            produto.baixar(quantidade);
        } else {
            produto.repor(quantidade);
        }
        return movimentacoes.save(new MovimentacaoEstoque(produto, tipo, origem, quantidade,
                precoUnitario, produto.getQuantidadeEstoque(), referenciaId, observacao, UsuarioLogado.loginOuNulo()));
    }

    @Transactional(readOnly = true)
    public Page<MovimentacaoResponse> historico(Long produtoId, Pageable pageable) {
        if (!produtos.existsById(produtoId)) {
            throw new NotFoundException("Produto %d não encontrado".formatted(produtoId));
        }
        return movimentacoes.findByProdutoIdOrderByDataMovimentacaoDescIdDesc(produtoId, pageable)
                .map(MovimentacaoResponse::from);
    }
}
