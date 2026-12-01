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

    public EstoqueService(ProdutoRepository produtos, MovimentacaoRepository movimentacoes) {
        this.produtos = produtos;
        this.movimentacoes = movimentacoes;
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
     * (MANDATORY impede chamadas sem transação, quando chamado por outro serviço).
     *
     * @param referenciaId a OS ou a venda que originou o movimento (nulo se MANUAL)
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public MovimentacaoEstoque aplicar(Produto produto, TipoMovimentacao tipo, BigDecimal quantidade,
                                       BigDecimal precoUnitario, OrigemMovimentacao origem,
                                       Long referenciaId, String observacao) {
        if (tipo == TipoMovimentacao.SAIDA) {
            produto.baixar(quantidade);
        } else {
            produto.repor(quantidade);
        }
        return movimentacoes.save(new MovimentacaoEstoque(produto, tipo, origem, quantidade,
                precoUnitario, produto.getQuantidadeEstoque(), referenciaId, observacao));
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
