package com.estoque.service;

import com.estoque.dto.ProdutoRequest;
import com.estoque.dto.ProdutoResponse;
import com.estoque.exception.BusinessException;
import com.estoque.exception.ConflictException;
import com.estoque.exception.NotFoundException;
import com.estoque.model.AcaoAuditada;
import com.estoque.model.Produto;
import com.estoque.model.UnidadeMedida;
import com.estoque.repository.OrdemServicoRepository;
import com.estoque.repository.ProdutoRepository;
import com.estoque.repository.VendaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import com.estoque.util.Like;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
public class ProdutoService {

    private final ProdutoRepository produtos;
    private final VendaRepository vendas;
    private final OrdemServicoRepository ordens;
    private final AuditoriaService auditoria;

    public ProdutoService(ProdutoRepository produtos, VendaRepository vendas, OrdemServicoRepository ordens,
                          AuditoriaService auditoria) {
        this.produtos = produtos;
        this.vendas = vendas;
        this.ordens = ordens;
        this.auditoria = auditoria;
    }

    @Transactional
    public ProdutoResponse criar(ProdutoRequest req) {
        String sku = Produto.normalizarSku(req.sku());
        if (produtos.existsBySku(sku)) {
            throw new ConflictException("Já existe um produto com o SKU " + sku);
        }
        String codigo = Produto.normalizarCodigoBarras(req.codigoBarras());
        if (codigo != null && produtos.existsByCodigoBarras(codigo)) {
            throw codigoEmUso(codigo);
        }
        Produto p = new Produto(sku, req.nome(), req.descricao(), req.precoCusto(),
                req.precoVenda(), req.estoqueMinimo(), req.unidade());
        p.definirCodigoBarras(codigo);
        return ProdutoResponse.from(produtos.save(p));
    }

    @Transactional
    public ProdutoResponse atualizar(Long id, ProdutoRequest req) {
        // trava antes de conferir se o produto já foi vendido ou usado em OS (troca de unidade): venda e OS
        // travam o produto ao ganhar o item, então quem chega depois enxerga o que o outro gravou
        Produto p = produtos.findByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Produto %d não encontrado".formatted(id)));
        String sku = Produto.normalizarSku(req.sku());
        if (produtos.existsBySkuAndIdNot(sku, id)) {
            throw new ConflictException("Já existe um produto com o SKU " + sku);
        }
        if (req.codigoBarras() != null) { // omitido mantém o atual; "" remove
            String codigo = Produto.normalizarCodigoBarras(req.codigoBarras());
            if (codigo != null && produtos.existsByCodigoBarrasAndIdNot(codigo, id)) {
                throw codigoEmUso(codigo);
            }
            p.definirCodigoBarras(codigo);
        }
        UnidadeMedida unidade = req.unidade() != null ? req.unidade() : p.getUnidade(); // omitida = mantém a atual
        if (unidade != p.getUnidade() && (vendas.existeItemComProduto(id) || ordens.existeItemComProduto(id))) {
            // vendas e OS guardam quantidades na unidade antiga: trocar quebraria devolução, estorno e baixa
            throw new BusinessException("Não é possível mudar a unidade de %s: o produto já foi vendido ou usado em OS"
                    .formatted(p.getSku()));
        }
        BigDecimal custoAnterior = p.getPrecoCusto();
        BigDecimal vendaAnterior = p.getPrecoVenda();
        p.atualizar(sku, req.nome(), req.descricao(), req.precoCusto(), req.precoVenda(), req.estoqueMinimo(),
                unidade);
        auditarPreco(p, "precoCusto", custoAnterior, p.getPrecoCusto());
        auditarPreco(p, "precoVenda", vendaAnterior, p.getPrecoVenda());
        return ProdutoResponse.from(p); // dirty checking grava no commit
    }

    private void auditarPreco(Produto p, String campo, BigDecimal anterior, BigDecimal novo) {
        if (anterior.compareTo(novo) != 0) {
            auditoria.registrar(AcaoAuditada.ALTERACAO_PRECO_PRODUTO, "PRODUTO", p.getId(), campo,
                    anterior, novo, "Produto " + p.getSku());
        }
    }

    @Transactional(readOnly = true)
    public ProdutoResponse buscar(Long id) {
        return ProdutoResponse.from(obter(id));
    }

    /** O que o leitor lê na tela de venda: só produto ativo. */
    @Transactional(readOnly = true)
    public ProdutoResponse buscarPorCodigoBarras(String codigo) {
        return produtos.findByCodigoBarrasAndAtivoTrue(codigo.trim()).map(ProdutoResponse::from)
                .orElseThrow(() -> new NotFoundException("Nenhum produto ativo com o código de barras " + codigo));
    }

    private static ConflictException codigoEmUso(String codigo) {
        return new ConflictException("Já existe um produto com o código de barras " + codigo);
    }

    @Transactional(readOnly = true)
    public Page<ProdutoResponse> listar(String q, boolean incluirInativos, Pageable pageable) {
        String texto = q == null ? "" : q.trim();
        return produtos.buscar(Like.literal(texto), texto, incluirInativos, pageable).map(ProdutoResponse::from);
    }

    /** Volta a vender um produto inativado. Sem efeito se já estiver ativo. */
    @Transactional
    public ProdutoResponse reativar(Long id) {
        Produto p = obter(id);
        p.reativar();
        return ProdutoResponse.from(p);
    }

    /** "Exclusão" lógica: produto com histórico não pode sumir (há movimentações e OS que o referenciam). */
    @Transactional
    public void inativar(Long id) {
        Produto p = produtos.findByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Produto %d não encontrado".formatted(id)));
        if (p.getQuantidadeEstoque().signum() > 0) {
            throw new BusinessException("Produto %s ainda tem %s em estoque; dê baixa antes de removê-lo"
                    .formatted(p.getSku(), p.formatar(p.getQuantidadeEstoque())));
        }
        p.inativar();
    }

    private Produto obter(Long id) {
        return produtos.findById(id)
                .orElseThrow(() -> new NotFoundException("Produto %d não encontrado".formatted(id)));
    }
}
