package com.estoque.service;

import com.estoque.dto.MovimentacaoRequest;
import com.estoque.dto.ProdutoRequest;
import com.estoque.model.TipoMovimentacao;
import com.estoque.repository.MovimentacaoRepository;
import com.estoque.repository.ProdutoRepository;
import com.estoque.security.TentativasLogin;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

/**
 * Sobe a aplicação inteira com H2 (perfil dev, Flyway incluído).
 * Um único contexto é reaproveitado por todas as classes que herdam desta.
 */
@SpringBootTest
@AutoConfigureMockMvc
public abstract class IntegrationTestBase {

    @Autowired protected JdbcTemplate jdbc;
    @Autowired protected MockMvc mvc;
    @Autowired protected ProdutoService produtoService;
    @Autowired protected EstoqueService estoqueService;
    @Autowired protected OrdemServicoService ordemServicoService;
    @Autowired protected ProdutoRepository produtoRepository;
    @Autowired protected MovimentacaoRepository movimentacaoRepository;
    @Autowired protected TentativasLogin tentativasLogin;

    @BeforeEach
    protected void limparBanco() {
        jdbc.execute("DELETE FROM auditoria");
        jdbc.execute("DELETE FROM movimentacoes_estoque");
        jdbc.execute("DELETE FROM itens_ordem_servico");
        jdbc.execute("DELETE FROM ordens_servico");
        jdbc.execute("DELETE FROM produtos");
        jdbc.execute("DELETE FROM usuarios WHERE login <> 'admin'"); // o admin do bootstrap fica
        tentativasLogin.limpar(); // contador de força bruta é estado em memória do contexto compartilhado
    }

    /** Cria um produto e, se pedido, dá entrada no estoque. Retorna o id. */
    protected Long produto(String sku, String custo, String venda, int estoque) {
        Long id = produtoService.criar(new ProdutoRequest(sku, "Produto " + sku, null,
                new BigDecimal(custo), new BigDecimal(venda), 0)).id();
        if (estoque > 0) {
            entrada(id, estoque);
        }
        return id;
    }

    protected void entrada(Long produtoId, int quantidade) {
        estoqueService.registrar(produtoId, new MovimentacaoRequest(TipoMovimentacao.ENTRADA, quantidade, null, "Carga"));
    }

    protected void saida(Long produtoId, int quantidade, String preco) {
        estoqueService.registrar(produtoId, new MovimentacaoRequest(TipoMovimentacao.SAIDA, quantidade,
                preco == null ? null : new BigDecimal(preco), "Venda"));
    }

    protected int saldo(Long produtoId) {
        return produtoRepository.findById(produtoId).orElseThrow().getQuantidadeEstoque();
    }
}
