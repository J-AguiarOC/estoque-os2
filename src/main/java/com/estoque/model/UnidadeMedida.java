package com.estoque.model;

/** Unidade em que o produto é estocado e vendido. UN e G só aceitam quantidades inteiras. */
public enum UnidadeMedida {
    UN(false),
    KG(true),
    G(false),
    M(true),
    L(true);

    private final boolean fracionavel;

    UnidadeMedida(boolean fracionavel) {
        this.fracionavel = fracionavel;
    }

    public boolean fracionavel() {
        return fracionavel;
    }
}
