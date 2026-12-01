package com.estoque.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Padroniza valores monetários em 2 casas decimais. */
public final class Dinheiro {

    public static final BigDecimal ZERO = new BigDecimal("0.00");

    private Dinheiro() {
    }

    public static BigDecimal de(BigDecimal valor) {
        return valor == null ? ZERO : valor.setScale(2, RoundingMode.HALF_UP);
    }
}
