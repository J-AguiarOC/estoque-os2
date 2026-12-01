package com.estoque.model;

/** Ações registradas na tabela de auditoria (coluna sem CHECK: novas ações não pedem migração). */
public enum AcaoAuditada {
    CANCELAMENTO_OS,
    ALTERACAO_PRECO_PRODUTO,
    PRECO_MANUAL_ITEM_OS,
    PRECO_MANUAL_VENDA,
    DESCONTO_ACIMA_LIMITE,
    CANCELAMENTO_VENDA,
    DEVOLUCAO_VENDA
}
