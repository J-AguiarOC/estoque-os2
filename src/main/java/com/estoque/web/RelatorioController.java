package com.estoque.web;

import com.estoque.dto.CurvaAbcResponse;
import com.estoque.dto.EstoqueValorResponse;
import com.estoque.dto.ProdutoResponse;
import com.estoque.service.RelatorioService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/relatorios")
@Tag(name = "Relatórios")
public class RelatorioController {

    private final RelatorioService relatorios;

    public RelatorioController(RelatorioService relatorios) {
        this.relatorios = relatorios;
    }

    @GetMapping("/baixo-estoque")
    public List<ProdutoResponse> baixoEstoque() {
        return relatorios.baixoEstoque();
    }

    @GetMapping("/estoque/valor")
    public EstoqueValorResponse valorEstoque() {
        return relatorios.valorEstoque();
    }

    @GetMapping("/estoque/valor/csv")
    public ResponseEntity<byte[]> valorEstoqueCsv() {
        return csv("valor-estoque.csv", relatorios.valorEstoqueCsv());
    }

    @GetMapping("/curva-abc")
    public CurvaAbcResponse curvaAbc(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fim) {
        return relatorios.curvaAbc(inicio, fim);
    }

    @GetMapping("/curva-abc/csv")
    public ResponseEntity<byte[]> curvaAbcCsv(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fim) {
        return csv("curva-abc.csv", relatorios.curvaAbcCsv(inicio, fim));
    }

    private static ResponseEntity<byte[]> csv(String arquivo, byte[] corpo) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(arquivo).build().toString())
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(corpo);
    }
}
