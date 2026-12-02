package com.estoque.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.LocalDateTime;
import java.util.Locale;

/**
 * Cliente da loja (escopo 4.2): nome obrigatório; documento, telefone e e-mail opcionais (LGPD: o mínimo).
 * Nunca é apagado, só inativado: vendas futuras vão referenciá-lo.
 */
@Entity
@Table(name = "clientes")
public class Cliente {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String nome;

    /** CPF ou CNPJ sem pontuação ({@link Documento}); único quando informado. */
    @Column(length = 14, unique = true)
    private String documento;

    @Column(length = 20)
    private String telefone;

    @Column(length = 120)
    private String email;

    @Column(nullable = false)
    private boolean ativo = true;

    @Column(nullable = false, updatable = false)
    private LocalDateTime dataCadastro;

    @Version
    private Long version;

    protected Cliente() {
    }

    public Cliente(String nome, String documento, String telefone, String email) {
        this.dataCadastro = LocalDateTime.now();
        atualizar(nome, documento, telefone, email);
    }

    /** Documento já normalizado pelo serviço (que confere a duplicidade antes). */
    public void atualizar(String nome, String documento, String telefone, String email) {
        this.nome = nome.trim();
        this.documento = Documento.normalizar(documento);
        this.telefone = vazioParaNulo(telefone);
        String e = vazioParaNulo(email);
        this.email = e == null ? null : e.toLowerCase(Locale.ROOT);
    }

    public void inativar() {
        this.ativo = false;
    }

    public void reativar() {
        this.ativo = true;
    }

    private static String vazioParaNulo(String texto) {
        return texto == null || texto.isBlank() ? null : texto.trim();
    }

    public Long getId() { return id; }
    public String getNome() { return nome; }
    public String getDocumento() { return documento; }
    public String getTelefone() { return telefone; }
    public String getEmail() { return email; }
    public boolean isAtivo() { return ativo; }
    public LocalDateTime getDataCadastro() { return dataCadastro; }
}
