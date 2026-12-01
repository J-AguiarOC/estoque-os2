package com.estoque.util;

import com.estoque.exception.BusinessException;
import com.estoque.model.UnidadeMedida;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Padroniza quantidades de estoque em 3 casas decimais (grama, milímetro, mililitro).
 * Diferente do dinheiro, quantidade nunca é arredondada: mais de 3 casas é erro.
 */
public final class Quantidade {

    public static final int CASAS = 3;
    public static final BigDecimal ZERO = new BigDecimal("0.000");
    /** Cabe em NUMERIC(15,3). */
    public static final BigDecimal MAXIMO = new BigDecimal("999999999999.999");

    private Quantidade() {
    }

    public static BigDecimal de(BigDecimal valor) {
        if (valor == null) {
            return ZERO;
        }
        if (valor.stripTrailingZeros().scale() > CASAS) {
            throw new BusinessException("A quantidade aceita no máximo %d casas decimais (recebido %s)"
                    .formatted(CASAS, valor.toPlainString()));
        }
        return valor.setScale(CASAS, RoundingMode.UNNECESSARY);
    }

    public static BigDecimal de(String valor) {
        return de(new BigDecimal(valor));
    }

    public static boolean ehInteira(BigDecimal valor) {
        return valor.signum() == 0 || valor.stripTrailingZeros().scale() <= 0;
    }

    /** Ex.: {@code 1,250 KG}. */
    public static String formatar(BigDecimal valor, UnidadeMedida unidade) {
        return de(valor).toPlainString().replace('.', ',') + " " + unidade.name();
    }
}
