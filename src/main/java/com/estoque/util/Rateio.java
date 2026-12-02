package com.estoque.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Rateio de um valor em centavos, proporcional a pesos, pelo maior resto: as partes somam exatamente o
 * valor e nenhuma passa da proporção arredondada para cima. Usado no desconto da venda entre os itens
 * (devolução e relatório por produto usam a mesma conta, então os números batem).
 */
public final class Rateio {

    private static final BigDecimal CENTAVO = new BigDecimal("0.01");

    private Rateio() {
    }

    /**
     * @param valor valor a ratear, 2 casas, &gt;= 0
     * @param pesos pesos &gt;= 0, na ordem dos itens; empate no resto fica com o que vem antes
     * @return uma parte por peso, 2 casas; tudo zero se o valor ou a soma dos pesos for zero
     */
    public static List<BigDecimal> proporcional(BigDecimal valor, List<BigDecimal> pesos) {
        int n = pesos.size();
        BigDecimal base = pesos.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        List<BigDecimal> partes = new ArrayList<>(n);
        if (valor.signum() == 0 || base.signum() == 0) {
            pesos.forEach(p -> partes.add(Dinheiro.ZERO));
            return partes;
        }
        BigDecimal[] resto = new BigDecimal[n];
        BigDecimal rateado = Dinheiro.ZERO;
        for (int k = 0; k < n; k++) {
            BigDecimal exato = valor.multiply(pesos.get(k)).divide(base, 10, RoundingMode.DOWN);
            BigDecimal parte = exato.setScale(2, RoundingMode.DOWN);
            partes.add(parte);
            resto[k] = exato.subtract(parte);
            rateado = rateado.add(parte);
        }
        int centavos = valor.subtract(rateado).divide(CENTAVO, 0, RoundingMode.UNNECESSARY).intValueExact();
        List<Integer> ordem = new ArrayList<>(n);
        for (int k = 0; k < n; k++) {
            ordem.add(k);
        }
        ordem.sort((a, b) -> resto[b].compareTo(resto[a])); // estável: empate fica com o que vem antes
        for (int k = 0; k < centavos; k++) {
            int idx = ordem.get(k);
            partes.set(idx, partes.get(idx).add(CENTAVO));
        }
        return partes;
    }
}
