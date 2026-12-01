package com.estoque.model;

/**
 * ABERTA -> EM_ANDAMENTO <-> AGUARDANDO_PECAS -> FINALIZADA
 * Qualquer estado não encerrado pode ir para CANCELADA.
 */
public enum StatusOrdemServico {
    ABERTA, EM_ANDAMENTO, AGUARDANDO_PECAS, FINALIZADA, CANCELADA;

    public boolean podeIrPara(StatusOrdemServico destino) {
        return switch (this) {
            case ABERTA -> destino == EM_ANDAMENTO || destino == CANCELADA;
            case EM_ANDAMENTO -> destino == AGUARDANDO_PECAS || destino == FINALIZADA || destino == CANCELADA;
            case AGUARDANDO_PECAS -> destino == EM_ANDAMENTO || destino == FINALIZADA || destino == CANCELADA;
            case FINALIZADA, CANCELADA -> false;
        };
    }

    public boolean isEncerrada() {
        return this == FINALIZADA || this == CANCELADA;
    }
}
