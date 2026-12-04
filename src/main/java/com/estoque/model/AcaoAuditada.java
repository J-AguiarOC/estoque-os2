package com.estoque.model;

/** Ações registradas na tabela de auditoria (coluna sem CHECK: novas ações não pedem migração). */
public enum AcaoAuditada {
    CANCELAMENTO_OS,
    ALTERACAO_PRECO_PRODUTO,
    PRECO_MANUAL_ITEM_OS,
    PRECO_MANUAL_VENDA,
    DESCONTO_ACIMA_LIMITE,
    CANCELAMENTO_VENDA,
    DEVOLUCAO_VENDA,
    CRIACAO_USUARIO,
    ALTERACAO_USUARIO,
    STATUS_USUARIO,
    /** Registra só que a senha foi trocada, e por quem; nunca a senha nem o hash. */
    REDEFINICAO_SENHA,
    /** Campo do cadastro de cliente alterado; o CPF/CNPJ vai mascarado (LGPD). */
    ALTERACAO_CLIENTE,
    STATUS_CLIENTE
}
