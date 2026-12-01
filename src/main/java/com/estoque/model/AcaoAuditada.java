package com.estoque.model;

/** Ações registradas na tabela de auditoria. O PDV vai acrescentar cancelamento de venda, devolução e desconto. */
public enum AcaoAuditada {
    CANCELAMENTO_OS,
    ALTERACAO_PRECO_PRODUTO,
    PRECO_MANUAL_ITEM_OS
}
