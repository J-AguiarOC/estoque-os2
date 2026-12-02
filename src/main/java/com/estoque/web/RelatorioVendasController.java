package com.estoque.web;

import com.estoque.dto.RelatorioVendas;
import com.estoque.dto.RelatorioVendas.Dia;
import com.estoque.dto.RelatorioVendas.Forma;
import com.estoque.dto.RelatorioVendas.Operador;
import com.estoque.dto.RelatorioVendas.TotalCaixas;
import com.estoque.dto.RelatorioVendas.TotalDevolucoes;
import com.estoque.service.RelatorioVendasCsv;
import com.estoque.service.RelatorioVendasService;
import com.estoque.service.RelatorioVendasService.Filtro;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * Relatórios de vendas e caixa (escopo 4.6), cada um em JSON e em CSV (Excel pt-BR).
 * Parâmetros: {@code de} e {@code ate} em dias inteiros (2026-12-31, inclusive; vazio = hoje) e
 * {@code operador} (login; vale para ADMIN e VENDAS: o CAIXA recebe sempre só os próprios dados).
 * Devoluções e cancelamentos contam no dia em que foram feitos.
 */
@RestController
@RequestMapping("/api/relatorios/vendas")
@Tag(name = "Relatórios de vendas")
public class RelatorioVendasController {

    private final RelatorioVendasService service;

    public RelatorioVendasController(RelatorioVendasService service) {
        this.service = service;
    }

    /** Totais do período e uma linha por dia. */
    @GetMapping("/periodo")
    public RelatorioVendas<Dia, Dia> periodo(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
                                            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
                                            @RequestParam(required = false) String operador) {
        return service.porDia(new Filtro(de, ate, operador));
    }

    @GetMapping("/periodo/csv")
    public ResponseEntity<byte[]> periodoCsv(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
                                             @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
                                             @RequestParam(required = false) String operador) {
        RelatorioVendas<Dia, Dia> r = service.porDia(new Filtro(de, ate, operador));
        return Respostas.csv(RelatorioVendasCsv.arquivo("vendas-por-dia", r), RelatorioVendasCsv.porDia(r));
    }

    /** Recebido, reembolsado e líquido por forma de pagamento (as quatro sempre). */
    @GetMapping("/formas")
    public RelatorioVendas<Forma, Forma> formas(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
                                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
                                               @RequestParam(required = false) String operador) {
        return service.porForma(new Filtro(de, ate, operador));
    }

    @GetMapping("/formas/csv")
    public ResponseEntity<byte[]> formasCsv(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
                                            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
                                            @RequestParam(required = false) String operador) {
        RelatorioVendas<Forma, Forma> r = service.porForma(new Filtro(de, ate, operador));
        return Respostas.csv(RelatorioVendasCsv.arquivo("vendas-por-forma", r), RelatorioVendasCsv.porForma(r));
    }

    @GetMapping("/operadores")
    public RelatorioVendas<Operador, Operador> operadores(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
                                                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
                                                         @RequestParam(required = false) String operador) {
        return service.porOperador(new Filtro(de, ate, operador));
    }

    @GetMapping("/operadores/csv")
    public ResponseEntity<byte[]> operadoresCsv(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
                                                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
                                                @RequestParam(required = false) String operador) {
        RelatorioVendas<Operador, Operador> r = service.porOperador(new Filtro(de, ate, operador));
        return Respostas.csv(RelatorioVendasCsv.arquivo("vendas-por-operador", r), RelatorioVendasCsv.porOperador(r));
    }

    /** Mais vendidos, pelo valor líquido (com o rateio do desconto da venda). */
    @GetMapping("/produtos")
    public RelatorioVendas<RelatorioVendas.Produto, RelatorioVendas.Produto> produtos(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @RequestParam(required = false) String operador) {
        return service.porProduto(new Filtro(de, ate, operador));
    }

    @GetMapping("/produtos/csv")
    public ResponseEntity<byte[]> produtosCsv(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
                                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
                                              @RequestParam(required = false) String operador) {
        var r = service.porProduto(new Filtro(de, ate, operador));
        return Respostas.csv(RelatorioVendasCsv.arquivo("produtos-mais-vendidos", r), RelatorioVendasCsv.porProduto(r));
    }

    /** Cancelamentos e devoluções feitos no período. */
    @GetMapping("/devolucoes")
    public RelatorioVendas<RelatorioVendas.Devolucao, TotalDevolucoes> devolucoes(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @RequestParam(required = false) String operador) {
        return service.devolucoes(new Filtro(de, ate, operador));
    }

    @GetMapping("/devolucoes/csv")
    public ResponseEntity<byte[]> devolucoesCsv(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
                                                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
                                                @RequestParam(required = false) String operador) {
        var r = service.devolucoes(new Filtro(de, ate, operador));
        return Respostas.csv(RelatorioVendasCsv.arquivo("cancelamentos-e-devolucoes", r), RelatorioVendasCsv.devolucoes(r));
    }

    /** Caixas fechados no período (pela data do fechamento): esperado, contado e diferença por forma. */
    @GetMapping("/caixas")
    public RelatorioVendas<RelatorioVendas.Caixa, TotalCaixas> caixas(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @RequestParam(required = false) String operador) {
        return service.caixas(new Filtro(de, ate, operador));
    }

    @GetMapping("/caixas/csv")
    public ResponseEntity<byte[]> caixasCsv(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
                                            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
                                            @RequestParam(required = false) String operador) {
        var r = service.caixas(new Filtro(de, ate, operador));
        return Respostas.csv(RelatorioVendasCsv.arquivo("fechamentos-de-caixa", r), RelatorioVendasCsv.caixas(r));
    }
}
