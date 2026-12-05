package com.estoque.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/** Registro imutável de auditoria: só construtor, nenhuma coluna atualizável. */
@Entity
@Table(name = "auditoria")
public class Auditoria {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private LocalDateTime dataHora;

    @Column(nullable = false, length = 50, updatable = false)
    private String usuarioLogin;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40, updatable = false)
    private AcaoAuditada acao;

    @Column(nullable = false, length = 30, updatable = false)
    private String entidade;

    @Column(nullable = false, updatable = false)
    private Long entidadeId;

    @Column(length = 50, updatable = false)
    private String campo;

    @Column(length = 255, updatable = false)
    private String valorAnterior;

    @Column(length = 255, updatable = false)
    private String valorNovo;

    @Column(length = 255, updatable = false)
    private String detalhe;

    protected Auditoria() {
    }

    public Auditoria(String usuarioLogin, AcaoAuditada acao, String entidade, Long entidadeId,
                     String campo, String valorAnterior, String valorNovo, String detalhe) {
        this.dataHora = LocalDateTime.now();
        this.usuarioLogin = usuarioLogin;
        this.acao = acao;
        this.entidade = entidade;
        this.entidadeId = entidadeId;
        this.campo = campo;
        this.valorAnterior = valorAnterior;
        this.valorNovo = valorNovo;
        this.detalhe = detalhe;
    }

    public Long getId() { return id; }
    public LocalDateTime getDataHora() { return dataHora; }
    public String getUsuarioLogin() { return usuarioLogin; }
    public AcaoAuditada getAcao() { return acao; }
    public String getEntidade() { return entidade; }
    public Long getEntidadeId() { return entidadeId; }
    public String getCampo() { return campo; }
    public String getValorAnterior() { return valorAnterior; }
    public String getValorNovo() { return valorNovo; }
    public String getDetalhe() { return detalhe; }
}
