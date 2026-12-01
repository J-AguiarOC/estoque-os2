package com.estoque.service;

import com.estoque.dto.ProdutoRequest;
import com.estoque.dto.ProdutoResponse;
import com.estoque.exception.BusinessException;
import com.estoque.exception.ConflictException;
import com.estoque.exception.NotFoundException;
import com.estoque.model.Produto;
import com.estoque.repository.ProdutoRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProdutoService {

    private final ProdutoRepository produtos;

    public ProdutoService(ProdutoRepository produtos) {
        this.produtos = produtos;
    }

    @Transactional
    public ProdutoResponse criar(ProdutoRequest req) {
        String sku = Produto.normalizarSku(req.sku());
        if (produtos.existsBySku(sku)) {
            throw new ConflictException("Já existe um produto com o SKU " + sku);
        }
        Produto p = new Produto(sku, req.nome(), req.descricao(), req.precoCusto(),
                req.precoVenda(), minimo(req));
        return ProdutoResponse.from(produtos.save(p));
    }

    @Transactional
    public ProdutoResponse atualizar(Long id, ProdutoRequest req) {
        Produto p = obter(id);
        String sku = Produto.normalizarSku(req.sku());
        if (produtos.existsBySkuAndIdNot(sku, id)) {
            throw new ConflictException("Já existe um produto com o SKU " + sku);
        }
        p.atualizar(sku, req.nome(), req.descricao(), req.precoCusto(), req.precoVenda(), minimo(req));
        return ProdutoResponse.from(p); // dirty checking grava no commit
    }

    @Transactional(readOnly = true)
    public ProdutoResponse buscar(Long id) {
        return ProdutoResponse.from(obter(id));
    }

    @Transactional(readOnly = true)
    public Page<ProdutoResponse> listar(String q, Pageable pageable) {
        return produtos.buscar(q == null ? "" : q.trim(), pageable).map(ProdutoResponse::from);
    }

    /** "Exclusão" lógica: produto com histórico não pode sumir (há movimentações e OS que o referenciam). */
    @Transactional
    public void inativar(Long id) {
        Produto p = produtos.findByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Produto %d não encontrado".formatted(id)));
        if (p.getQuantidadeEstoque() > 0) {
            throw new BusinessException("Produto %s ainda tem %d unidade(s) em estoque; dê baixa antes de removê-lo"
                    .formatted(p.getSku(), p.getQuantidadeEstoque()));
        }
        p.inativar();
    }

    private Produto obter(Long id) {
        return produtos.findById(id)
                .orElseThrow(() -> new NotFoundException("Produto %d não encontrado".formatted(id)));
    }

    private static int minimo(ProdutoRequest req) {
        return req.estoqueMinimo() == null ? 0 : req.estoqueMinimo();
    }
}
