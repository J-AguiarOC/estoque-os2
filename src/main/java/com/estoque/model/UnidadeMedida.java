package com.estoque.model;

/** Unidade em que o produto é estocado e vendido. UN, CX, PCT e G só aceitam quantidades inteiras. */
public enum UnidadeMedida {
    UN(false),
    CX(false),
    PCT(false),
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
