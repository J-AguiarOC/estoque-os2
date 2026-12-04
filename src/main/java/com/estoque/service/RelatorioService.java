package com.estoque.service;

import com.estoque.dto.ConsumoProduto;
import com.estoque.dto.CurvaAbcItem;
import com.estoque.dto.CurvaAbcResponse;
import com.estoque.dto.EstoqueValorItem;
import com.estoque.dto.EstoqueValorResponse;
import com.estoque.dto.ProdutoResponse;
import com.estoque.exception.BusinessException;
import com.estoque.repository.MovimentacaoRepository;
import com.estoque.repository.ProdutoRepository;
import com.estoque.util.Csv;
import com.estoque.util.Dinheiro;
import com.estoque.util.Periodos;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Function;

@Service
@Transactional(readOnly = true)
public class RelatorioService {

    private static final int JANELA_PADRAO_DIAS = 30;

    private final ProdutoRepository produtos;
    private final MovimentacaoRepository movimentacoes;

    public RelatorioService(ProdutoRepository produtos, MovimentacaoRepository movimentacoes) {
        this.produtos = produtos;
        this.movimentacoes = movimentacoes;
    }

    public List<ProdutoResponse> baixoEstoque() {
        return produtos.findAbaixoDoMinimo().stream().map(ProdutoResponse::from).toList();
    }

    /** Uma única consulta (projeção); totais calculados a partir da mesma lista. */
    public EstoqueValorResponse valorEstoque() {
        List<EstoqueValorItem> itens = produtos.itensComEstoque();
        BigDecimal custo = somar(itens, EstoqueValorItem::valorCusto);
        BigDecimal venda = somar(itens, EstoqueValorItem::valorVenda);
        return new EstoqueValorResponse(custo, venda, venda.subtract(custo), itens);
    }

    /**
     * Curva ABC sobre o valor das SAÍDAS no período, descontadas as devoluções de venda feitas no período
     * (datas inclusivas; padrão: últimos 30 dias; no máximo {@value Periodos#MAXIMO_DIAS} dias, 422).
     */
    public CurvaAbcResponse curvaAbc(LocalDate inicio, LocalDate fim) {
        LocalDate ate = fim != null ? fim : LocalDate.now();
        LocalDate de = inicio != null ? inicio : ate.minusDays(JANELA_PADRAO_DIAS);
        if (de.isAfter(ate)) {
            throw new BusinessException("A data inicial não pode ser posterior à data final");
        }
        if (de.getYear() < Periodos.ANO_MINIMO || ate.getYear() > Periodos.ANO_MAXIMO || Periodos.longoDemais(de, ate)) {
            throw new BusinessException(Periodos.mensagemLongoDemais() + ", entre %d e %d"
                    .formatted(Periodos.ANO_MINIMO, Periodos.ANO_MAXIMO));
        }
        List<ConsumoProduto> consumos = movimentacoes.consumoPorProduto(
                de.atStartOfDay(), ate.plusDays(1).atStartOfDay());
        BigDecimal total = consumos.stream().map(ConsumoProduto::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new CurvaAbcResponse(de, ate, Dinheiro.de(total), CurvaAbc.calcular(consumos));
    }

    public byte[] valorEstoqueCsv() {
        List<List<Object>> linhas = valorEstoque().itens().stream()
                .map(i -> List.<Object>of(i.sku(), i.nome(), i.unidade().name(), i.quantidade(),
                        i.precoCusto(), i.precoVenda(),
                        i.valorCusto(), i.valorVenda()))
                .toList();
        return Csv.gerar(List.of("SKU", "Produto", "Unidade", "Quantidade", "Preço custo", "Preço venda",
                "Valor custo", "Valor venda"), linhas);
    }

    public byte[] curvaAbcCsv(LocalDate inicio, LocalDate fim) {
        List<CurvaAbcItem> itens = curvaAbc(inicio, fim).itens();
        List<List<Object>> linhas = new java.util.ArrayList<>(itens.size());
        for (int i = 0; i < itens.size(); i++) {
            CurvaAbcItem it = itens.get(i);
            linhas.add(List.<Object>of(i + 1, it.sku(), it.nome(), it.valor(), it.percentual(),
                    it.percentualAcumulado(), it.classe().name()));
        }
        return Csv.gerar(List.of("Posição", "SKU", "Produto", "Valor", "% do total", "% acumulado", "Classe"), linhas);
    }

    private static BigDecimal somar(List<EstoqueValorItem> itens, Function<EstoqueValorItem, BigDecimal> campo) {
        return itens.stream().map(campo).reduce(Dinheiro.ZERO, BigDecimal::add);
    }
}
