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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Sobe a aplicação inteira com H2 (perfil dev, Flyway incluído).
 * Um único contexto é reaproveitado por todas as classes que herdam desta.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
// a senha do admin dos testes não depende de ADMIN_PASSWORD estar definido na máquina (AUDITORIA #34)
@TestPropertySource(properties = "app.bootstrap.admin.password=admin123")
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
        jdbc.execute("DELETE FROM movimentacoes_estoque"); // referencia vendas
        jdbc.execute("DELETE FROM reembolsos");
        jdbc.execute("DELETE FROM itens_devolucao");
        jdbc.execute("DELETE FROM devolucoes");
        jdbc.execute("DELETE FROM pagamentos");
        jdbc.execute("DELETE FROM itens_venda");
        jdbc.execute("DELETE FROM vendas");
        jdbc.execute("UPDATE sequencias SET ultimo_valor = 0");
        jdbc.execute("DELETE FROM conferencias_caixa");
        jdbc.execute("DELETE FROM movimentos_caixa");
        jdbc.execute("DELETE FROM caixas");
        jdbc.execute("DELETE FROM itens_ordem_servico");
        jdbc.execute("DELETE FROM ordens_servico");
        jdbc.execute("DELETE FROM produtos");
        jdbc.execute("DELETE FROM clientes");
        jdbc.execute("DELETE FROM usuarios WHERE login <> 'admin'"); // o admin do bootstrap fica
        tentativasLogin.limpar(); // contador de força bruta é estado em memória do contexto compartilhado
    }

    /** Cria um produto e, se pedido, dá entrada no estoque. Retorna o id. */
    protected Long produto(String sku, String custo, String venda, int estoque) {
        Long id = produtoService.criar(new ProdutoRequest(sku, "Produto " + sku, null,
                new BigDecimal(custo), new BigDecimal(venda), null, null)).id();
        if (estoque > 0) {
            entrada(id, estoque);
        }
        return id;
    }

    protected void entrada(Long produtoId, int quantidade) {
        entrada(produtoId, String.valueOf(quantidade));
    }

    protected void entrada(Long produtoId, String quantidade) {
        estoqueService.registrar(produtoId, new MovimentacaoRequest(TipoMovimentacao.ENTRADA,
                new BigDecimal(quantidade), null, "Carga"));
    }

    protected void saida(Long produtoId, int quantidade, String preco) {
        saida(produtoId, String.valueOf(quantidade), preco);
    }

    protected void saida(Long produtoId, String quantidade, String preco) {
        estoqueService.registrar(produtoId, new MovimentacaoRequest(TipoMovimentacao.SAIDA, new BigDecimal(quantidade),
                preco == null ? null : new BigDecimal(preco), "Venda"));
    }

    protected BigDecimal saldo(Long produtoId) {
        return produtoRepository.findById(produtoId).orElseThrow().getQuantidadeEstoque();
    }

    /** Compara pelo valor (5 == 5.000). */
    protected void assertSaldo(Long produtoId, String esperado) {
        assertThat(saldo(produtoId)).isEqualByComparingTo(esperado);
    }
}
