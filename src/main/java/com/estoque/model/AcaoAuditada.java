package com.estoque.model;

/** Ações registradas na tabela de auditoria. A 4D vai acrescentar cancelamento de venda e devolução. */
public enum AcaoAuditada {
    CANCELAMENTO_OS,
    ALTERACAO_PRECO_PRODUTO,
    PRECO_MANUAL_ITEM_OS,
    PRECO_MANUAL_VENDA,
    DESCONTO_ACIMA_LIMITE
}
