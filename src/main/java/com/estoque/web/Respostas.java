package com.estoque.web;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;

/** Respostas que não são JSON: arquivo CSV para baixar e cupom HTML para imprimir. */
final class Respostas {

    /** O cupom só tem estilo embutido: nada de script, nada externo. */
    static final String CSP_CUPOM = "default-src 'none'; style-src 'unsafe-inline'";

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
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(html);
    }
}
