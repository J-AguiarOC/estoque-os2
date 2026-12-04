package com.estoque.web;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;

/** Respostas que não são JSON: arquivo CSV para baixar e cupom HTML para imprimir. */
final class Respostas {

    /**
     * O cupom só tem estilo embutido: nada de script, nada externo. Aberto direto numa aba, fica numa origem
     * isolada (sandbox) e nenhum site o embute (AUDITORIA #59). A tela o mostra num iframe srcdoc com sandbox,
     * que não depende deste cabeçalho.
     */
    static final String CSP_CUPOM = "default-src 'none'; style-src 'unsafe-inline'; sandbox; frame-ancestors 'none'";

    private Respostas() {
    }

    static ResponseEntity<byte[]> csv(String arquivo, byte[] corpo) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(arquivo).build().toString())
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(corpo);
    }

    static ResponseEntity<String> cupom(String html) {
        return ResponseEntity.ok()
                .contentType(new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8))
                .header("Content-Security-Policy", CSP_CUPOM)
                .header("X-Content-Type-Options", "nosniff") // explícito: não depende do padrão do Spring Security
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(html);
    }
}
