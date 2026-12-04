package com.estoque.service;

import com.estoque.dto.RelatorioVendas;
import com.estoque.dto.RelatorioVendas.Dia;
import com.estoque.dto.RelatorioVendas.Forma;
import com.estoque.dto.RelatorioVendas.FormaCaixa;
import com.estoque.dto.RelatorioVendas.ItemDevolvido;
import com.estoque.dto.RelatorioVendas.Operador;
import com.estoque.dto.RelatorioVendas.Reembolso;
import com.estoque.dto.RelatorioVendas.TotalCaixas;
import com.estoque.dto.RelatorioVendas.TotalDevolucoes;
import com.estoque.exception.BusinessException;
import com.estoque.exception.CampoInvalidoException;
import com.estoque.model.Caixa;
import com.estoque.model.ConferenciaCaixa;
import com.estoque.model.Devolucao;
import com.estoque.model.FormaPagamento;
import com.estoque.model.ItemDevolucao;
import com.estoque.model.Perfil;
import com.estoque.model.Produto;
import com.estoque.model.StatusCaixa;
import com.estoque.model.TipoDevolucao;
import com.estoque.model.TipoMovimentoCaixa;
import com.estoque.repository.RelatorioVendasRepository;
import com.estoque.security.UsuarioLogado;
import com.estoque.util.Dinheiro;
import com.estoque.util.Periodos;
import com.estoque.util.Quantidade;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Relatórios de vendas e caixa (escopo 4.6). Regra de datas e significado de cada coluna em
 * {@link RelatorioVendas}. ADMIN e VENDAS veem todos os operadores (filtro opcional); os demais (o CAIXA)
 * veem só os próprios dados, qualquer que seja o operador pedido.
 */
@Service
@Transactional(readOnly = true)
public class RelatorioVendasService {

    /** Período em dias inteiros (inclusive); vazio = hoje. {@code operador} vazio = todos. */
    public record Filtro(LocalDate de, LocalDate ate, String operador) {
    }

    /** Filtro resolvido: datas preenchidas, período semiaberto [inicio, fim) e o operador efetivo. */
    private record Periodo(LocalDate de, LocalDate ate, String operador) {
        LocalDateTime inicio() {
            return de.atStartOfDay();
        }

        LocalDateTime fim() {
            return ate.plusDays(1).atStartOfDay();
        }

        <L, T> RelatorioVendas<L, T> com(List<L> linhas, T total) {
            return new RelatorioVendas<>(de, ate, operador, linhas, total);
        }
    }

    private final RelatorioVendasRepository repo;
    private final CaixaService caixas;

    public RelatorioVendasService(RelatorioVendasRepository repo, CaixaService caixas) {
        this.repo = repo;
        this.caixas = caixas;
    }

    // ---------- por dia ----------

    public RelatorioVendas<Dia, Dia> porDia(Filtro filtro) {
        Periodo p = resolver(filtro);
        Map<LocalDate, Object[]> vendas = new HashMap<>();
        Map<LocalDate, Object[]> devolucoes = new HashMap<>();
        Map<LocalDate, Canceladas> canceladas = new HashMap<>();
        repo.vendasPorDia(p.inicio(), p.fim(), p.operador()).forEach(r -> vendas.put(data(r[0]), r));
        repo.devolucoesPorDia(p.inicio(), p.fim(), p.operador()).forEach(r -> devolucoes.put(data(r[0]), r));

        List<Dia> dias = new ArrayList<>();
        for (LocalDate dia : new TreeSet<>(union(vendas.keySet(), devolucoes.keySet()))) {
            Object[] v = vendas.get(dia);
            Object[] d = devolucoes.get(dia);
            Canceladas c = v == null ? Canceladas.NENHUMA : new Canceladas(contagem(v[5]), dinheiro(v[6]));
            canceladas.put(dia, c);
            dias.add(dia(dia, v == null ? 0 : contagem(v[1]), v == null ? Dinheiro.ZERO : dinheiro(v[2]),
                    v == null ? Dinheiro.ZERO : dinheiro(v[3]), v == null ? Dinheiro.ZERO : dinheiro(v[4]),
                    d == null ? 0 : contagem(d[1]), d == null ? Dinheiro.ZERO : dinheiro(d[2]), c));
        }
        Canceladas todas = canceladas.values().stream().reduce(Canceladas.NENHUMA, Canceladas::mais);
        Dia total = dia(null, dias.stream().mapToLong(Dia::vendas).sum(), somar(dias, Dia::bruto),
                somar(dias, Dia::descontos), somar(dias, Dia::vendido),
                dias.stream().mapToLong(Dia::devolucoes).sum(), somar(dias, Dia::devolvido), todas);
        return p.com(dias, total);
    }

    /** Vendas canceladas (quantas e o total delas): ficam fora do ticket médio (AUDITORIA #50). */
    private record Canceladas(long quantidade, BigDecimal valor) {
        static final Canceladas NENHUMA = new Canceladas(0, Dinheiro.ZERO);

        Canceladas mais(Canceladas o) {
            return new Canceladas(quantidade + o.quantidade, valor.add(o.valor));
        }
    }

    private static Dia dia(LocalDate dia, long vendas, BigDecimal bruto, BigDecimal descontos, BigDecimal vendido,
                           long devolucoes, BigDecimal devolvido, Canceladas canceladas) {
        return new Dia(dia, vendas, bruto, descontos, vendido, devolucoes, devolvido, vendido.subtract(devolvido),
                ticketMedio(vendido.subtract(canceladas.valor()), vendas - canceladas.quantidade()));
    }

    // ---------- por forma de pagamento ----------

    public RelatorioVendas<Forma, Forma> porForma(Filtro filtro) {
        Periodo p = resolver(filtro);
        Map<FormaPagamento, Object[]> recebido = new EnumMap<>(FormaPagamento.class);
        Map<FormaPagamento, Object[]> reembolsado = new EnumMap<>(FormaPagamento.class);
        repo.pagamentosPorForma(p.inicio(), p.fim(), p.operador()).forEach(r -> recebido.put((FormaPagamento) r[0], r));
        repo.reembolsosPorForma(p.inicio(), p.fim(), p.operador()).forEach(r -> reembolsado.put((FormaPagamento) r[0], r));

        // as quatro formas sempre, na ordem do fechamento do caixa
        List<Forma> formas = new ArrayList<>();
        for (FormaPagamento forma : FormaPagamento.values()) {
            Object[] v = recebido.get(forma);
            Object[] d = reembolsado.get(forma);
            BigDecimal entrou = v == null ? Dinheiro.ZERO : dinheiro(v[2]);
            BigDecimal saiu = d == null ? Dinheiro.ZERO : dinheiro(d[2]);
            formas.add(new Forma(forma, v == null ? 0 : contagem(v[1]), entrou, d == null ? 0 : contagem(d[1]), saiu,
                    entrou.subtract(saiu)));
        }
        // no total, a contagem é de vendas e devoluções distintas (pagamento misto conta uma vez); as
        // devoluções pelo caixa de onde saiu o reembolso, como nas linhas
        RelatorioVendas<Dia, Dia> dias = porDia(filtro);
        Forma total = new Forma(null, dias.total().vendas(), somar(formas, Forma::recebido),
                repo.contarDevolucoesPeloCaixa(p.inicio(), p.fim(), p.operador()), somar(formas, Forma::reembolsado),
                somar(formas, Forma::liquido));
        return p.com(formas, total);
    }

    // ---------- por operador ----------

    public RelatorioVendas<Operador, Operador> porOperador(Filtro filtro) {
        Periodo p = resolver(filtro);
        Map<String, Object[]> vendas = new HashMap<>();
        Map<String, Object[]> devolucoes = new HashMap<>();
        Map<String, String> nomes = new HashMap<>();
        Map<String, Canceladas> canceladas = new HashMap<>();
        for (Object[] r : repo.vendasPorOperador(p.inicio(), p.fim(), p.operador())) {
            canceladas.put((String) r[0], new Canceladas(contagem(r[4]), dinheiro(r[5])));
            vendas.put((String) r[0], r);
            nomes.put((String) r[0], (String) r[1]);
        }
        for (Object[] r : repo.devolucoesPorOperador(p.inicio(), p.fim(), p.operador())) {
            devolucoes.put((String) r[0], r);
            nomes.put((String) r[0], (String) r[1]);
        }
        List<Operador> linhas = new ArrayList<>();
        for (String login : nomes.keySet()) {
            Object[] v = vendas.get(login);
            Object[] d = devolucoes.get(login);
            linhas.add(operador(login, nomes.get(login), v == null ? 0 : contagem(v[2]),
                    v == null ? Dinheiro.ZERO : dinheiro(v[3]), d == null ? 0 : contagem(d[2]),
                    d == null ? Dinheiro.ZERO : dinheiro(d[3]), canceladas.getOrDefault(login, Canceladas.NENHUMA)));
        }
        linhas.sort(Comparator.comparing(Operador::liquido).reversed().thenComparing(Operador::operador));
        Canceladas todas = canceladas.values().stream().reduce(Canceladas.NENHUMA, Canceladas::mais);
        Operador total = operador(null, null, linhas.stream().mapToLong(Operador::vendas).sum(),
                somar(linhas, Operador::vendido), linhas.stream().mapToLong(Operador::devolucoes).sum(),
                somar(linhas, Operador::devolvido), todas);
        return p.com(linhas, total);
    }

    private static Operador operador(String login, String nome, long vendas, BigDecimal vendido, long devolucoes,
                                     BigDecimal devolvido, Canceladas canceladas) {
        return new Operador(login, nome, vendas, vendido, devolucoes, devolvido, vendido.subtract(devolvido),
                ticketMedio(vendido.subtract(canceladas.valor()), vendas - canceladas.quantidade()));
    }

    // ---------- por produto ----------

    public RelatorioVendas<RelatorioVendas.Produto, RelatorioVendas.Produto> porProduto(Filtro filtro) {
        Periodo p = resolver(filtro);
        List<VendasPorProduto.ItemVendido> itens = repo.itensVendidos(p.inicio(), p.fim(), p.operador()).stream()
                .map(r -> new VendasPorProduto.ItemVendido(((Number) r[0]).longValue(), dinheiro(r[1]),
                        ((Number) r[2]).longValue(), quantidade(r[3]), dinheiro(r[4])))
                .toList();
        Map<Long, VendasPorProduto.Soma> vendido = VendasPorProduto.somar(itens);
        Map<Long, VendasPorProduto.Soma> devolvido = new HashMap<>();
        for (Object[] r : repo.itensDevolvidos(p.inicio(), p.fim(), p.operador())) {
            devolvido.put(((Number) r[0]).longValue(), new VendasPorProduto.Soma(quantidade(r[1]), dinheiro(r[2])));
        }
        List<Long> ids = new ArrayList<>(union(vendido.keySet(), devolvido.keySet()));
        Map<Long, Produto> produtos = ids.isEmpty() ? Map.of()
                : repo.produtos(ids).stream().collect(Collectors.toMap(Produto::getId, x -> x));

        List<RelatorioVendas.Produto> linhas = new ArrayList<>();
        for (Long id : ids) {
            Produto prod = produtos.get(id);
            VendasPorProduto.Soma v = vendido.getOrDefault(id, VendasPorProduto.Soma.ZERO);
            VendasPorProduto.Soma d = devolvido.getOrDefault(id, VendasPorProduto.Soma.ZERO);
            linhas.add(new RelatorioVendas.Produto(id, prod.getSku(), prod.getNome(), prod.getUnidade(),
                    v.quantidade(), v.valor(), d.quantidade(), d.valor(),
                    v.quantidade().subtract(d.quantidade()), v.valor().subtract(d.valor())));
        }
        linhas.sort(Comparator.comparing(RelatorioVendas.Produto::valorLiquido).reversed()
                .thenComparing(RelatorioVendas.Produto::sku));
        RelatorioVendas.Produto total = new RelatorioVendas.Produto(null, null, null, null, null,
                somar(linhas, RelatorioVendas.Produto::valorVendido), null,
                somar(linhas, RelatorioVendas.Produto::valorDevolvido), null,
                somar(linhas, RelatorioVendas.Produto::valorLiquido));
        return p.com(linhas, total);
    }

    // ---------- cancelamentos e devoluções ----------

    public RelatorioVendas<RelatorioVendas.Devolucao, TotalDevolucoes> devolucoes(Filtro filtro) {
        Periodo p = resolver(filtro);
        List<Devolucao> lista = repo.devolucoes(p.inicio(), p.fim(), p.operador());
        Map<Long, List<ItemDevolvido>> itens = new HashMap<>();
        if (!lista.isEmpty()) {
            for (ItemDevolucao i : repo.itensDasDevolucoes(lista.stream().map(Devolucao::getId).toList())) {
                itens.computeIfAbsent(i.getDevolucao().getId(), k -> new ArrayList<>())
                        .add(new ItemDevolvido(i.getItemVenda().getSku(), i.getItemVenda().getNome(),
                                i.getItemVenda().getUnidade(), i.getQuantidade(), i.getValor()));
            }
        }
        Map<FormaPagamento, BigDecimal> porForma = new EnumMap<>(FormaPagamento.class);
        List<RelatorioVendas.Devolucao> linhas = new ArrayList<>();
        for (Devolucao d : lista) {
            List<Reembolso> reembolsos = d.getReembolsos().stream()
                    .map(r -> new Reembolso(r.getForma(), r.getValor())).toList();
            reembolsos.forEach(r -> porForma.merge(r.forma(), r.valor(), BigDecimal::add));
            linhas.add(new RelatorioVendas.Devolucao(d.getId(), d.getDataHora(), d.getTipo(), d.getVenda().getId(),
                    d.getVenda().getNumero(), d.getVenda().getOperador().getLogin(), d.getUsuarioLogin(),
                    d.getMotivo(), d.getCaixa().getId(), d.getValor(), itens.getOrDefault(d.getId(), List.of()),
                    reembolsos));
        }
        long cancelamentos = linhas.stream().filter(l -> l.tipo() == TipoDevolucao.CANCELAMENTO).count();
        TotalDevolucoes total = new TotalDevolucoes(cancelamentos, linhas.size() - cancelamentos,
                somar(linhas, RelatorioVendas.Devolucao::valor),
                porForma.entrySet().stream().map(e -> new Reembolso(e.getKey(), Dinheiro.de(e.getValue()))).toList());
        return p.com(linhas, total);
    }

    // ---------- fechamentos de caixa ----------

    /** Caixas fechados no período (pela data do fechamento), do mais antigo para o mais novo. */
    public RelatorioVendas<RelatorioVendas.Caixa, TotalCaixas> caixas(Filtro filtro) {
        Periodo p = resolver(filtro);
        List<RelatorioVendas.Caixa> linhas = montar(
                repo.caixasFechados(StatusCaixa.FECHADO, p.inicio(), p.fim(), p.operador()));
        Map<FormaPagamento, FormaCaixa> formas = new EnumMap<>(FormaPagamento.class);
        for (RelatorioVendas.Caixa c : linhas) {
            for (FormaCaixa f : c.formas()) {
                formas.merge(f.forma(), f, (a, b) -> new FormaCaixa(a.forma(), a.vendas().add(b.vendas()),
                        a.reembolsos().add(b.reembolsos()), a.esperado().add(b.esperado()),
                        a.contado().add(b.contado()), a.diferenca().add(b.diferenca())));
            }
        }
        TotalCaixas total = new TotalCaixas(linhas.size(), List.copyOf(formas.values()),
                somar(linhas, RelatorioVendas.Caixa::totalEsperado), somar(linhas, RelatorioVendas.Caixa::totalContado),
                somar(linhas, RelatorioVendas.Caixa::diferenca));
        return p.com(linhas, total);
    }

    /**
     * Fechamento de um caixa, para o comprovante de 80 mm. Mesma regra de acesso da consulta do caixa
     * (o alheio dá 404). Caixa aberto dá 422: o fechamento é cego, o esperado só aparece depois.
     */
    public RelatorioVendas.Caixa fechamento(Long caixaId) {
        Caixa caixa = caixas.consultavel(caixaId);
        if (caixa.isAberto()) {
            throw new BusinessException("O caixa %d ainda está aberto: o resumo do fechamento sai depois de fechar"
                    .formatted(caixaId));
        }
        return montar(List.of(caixa)).getFirst();
    }

    private List<RelatorioVendas.Caixa> montar(List<Caixa> lista) {
        if (lista.isEmpty()) {
            return List.of();
        }
        List<Long> ids = lista.stream().map(Caixa::getId).toList();
        Map<Long, Map<Object, BigDecimal>> movimentos = somaPorCaixa(repo.movimentosPorCaixa(ids));
        Map<Long, Map<Object, BigDecimal>> recebido = somaPorCaixa(repo.recebidoPorCaixa(ids));
        Map<Long, Map<Object, BigDecimal>> reembolsado = somaPorCaixa(repo.reembolsadoPorCaixa(ids));
        Map<Long, Long> vendas = contagemPorCaixa(repo.vendasPorCaixa(ids));
        Map<Long, Long> devolucoes = contagemPorCaixa(repo.devolucoesPorCaixa(ids));

        List<RelatorioVendas.Caixa> linhas = new ArrayList<>(lista.size());
        for (Caixa c : lista) {
            Map<FormaPagamento, ConferenciaCaixa> conferidas = new EnumMap<>(FormaPagamento.class);
            c.getConferencias().forEach(cf -> conferidas.put(cf.getFormaPagamento(), cf));
            List<FormaCaixa> formas = new ArrayList<>();
            for (FormaPagamento forma : FormaPagamento.values()) {
                ConferenciaCaixa cf = conferidas.get(forma);
                formas.add(new FormaCaixa(forma, valor(recebido, c.getId(), forma), valor(reembolsado, c.getId(), forma),
                        cf == null ? Dinheiro.ZERO : cf.getValorEsperado(),
                        cf == null ? Dinheiro.ZERO : cf.getValorContado(),
                        cf == null ? Dinheiro.ZERO : cf.getDiferenca()));
            }
            linhas.add(new RelatorioVendas.Caixa(c.getId(), c.getOperador().getLogin(), c.getDataAbertura(),
                    c.getDataFechamento(), c.getFechadoPor(), c.getObservacaoFechamento(),
                    vendas.getOrDefault(c.getId(), 0L), devolucoes.getOrDefault(c.getId(), 0L), c.getFundoTroco(),
                    valor(movimentos, c.getId(), TipoMovimentoCaixa.SUPRIMENTO),
                    valor(movimentos, c.getId(), TipoMovimentoCaixa.SANGRIA), formas,
                    c.getTotalEsperado(), c.getTotalContado(), c.getDiferenca()));
        }
        return linhas;
    }

    private static Map<Long, Map<Object, BigDecimal>> somaPorCaixa(List<Object[]> linhas) {
        Map<Long, Map<Object, BigDecimal>> m = new HashMap<>();
        for (Object[] r : linhas) {
            m.computeIfAbsent(((Number) r[0]).longValue(), k -> new HashMap<>()).put(r[1], dinheiro(r[2]));
        }
        return m;
    }

    private static Map<Long, Long> contagemPorCaixa(List<Object[]> linhas) {
        Map<Long, Long> m = new HashMap<>();
        linhas.forEach(r -> m.put(((Number) r[0]).longValue(), contagem(r[1])));
        return m;
    }

    private static BigDecimal valor(Map<Long, Map<Object, BigDecimal>> m, Long caixaId, Object chave) {
        return m.getOrDefault(caixaId, Map.of()).getOrDefault(chave, Dinheiro.ZERO);
    }

    // ---------- filtro e conversões ----------

    private static Periodo resolver(Filtro f) {
        Periodos.conferirAno(f.de(), "de");
        Periodos.conferirAno(f.ate(), "ate");
        LocalDate ate = f.ate() != null ? f.ate() : (f.de() != null ? f.de() : LocalDate.now());
        LocalDate de = f.de() != null ? f.de() : ate;
        if (de.isAfter(ate)) {
            throw new CampoInvalidoException("de", "A data inicial deve ser anterior ou igual à final");
        }
        if (Periodos.longoDemais(de, ate)) {
            throw new CampoInvalidoException("de", Periodos.mensagemLongoDemais());
        }
        boolean veTodos = UsuarioLogado.possui(Perfil.ADMIN) || UsuarioLogado.possui(Perfil.VENDAS);
        String operador = veTodos
                ? (f.operador() == null || f.operador().isBlank() ? null : f.operador().trim())
                : UsuarioLogado.login();
        return new Periodo(de, ate, operador);
    }

    private static BigDecimal ticketMedio(BigDecimal vendido, long vendas) {
        return vendas == 0 ? Dinheiro.ZERO : vendido.divide(BigDecimal.valueOf(vendas), 2, RoundingMode.HALF_UP);
    }

    /** O H2 e o PostgreSQL podem devolver o cast para data como LocalDate ou java.sql.Date. */
    private static LocalDate data(Object valor) {
        return valor instanceof java.sql.Date d ? d.toLocalDate() : (LocalDate) valor;
    }

    private static long contagem(Object valor) {
        return valor == null ? 0 : ((Number) valor).longValue();
    }

    private static BigDecimal dinheiro(Object valor) {
        return valor == null ? Dinheiro.ZERO : Dinheiro.de((BigDecimal) valor);
    }

    private static BigDecimal quantidade(Object valor) {
        return valor == null ? Quantidade.ZERO : Quantidade.de((BigDecimal) valor);
    }

    private static <K> Set<K> union(Set<K> a, Set<K> b) {
        Set<K> u = new LinkedHashSet<>(a);
        u.addAll(b);
        return u;
    }

    private static <T> BigDecimal somar(List<T> linhas, Function<T, BigDecimal> campo) {
        return linhas.stream().map(campo).reduce(Dinheiro.ZERO, BigDecimal::add);
    }
}
