package com.estoque.service;

import com.estoque.dto.ClasseAbc;
import com.estoque.dto.ConsumoProduto;
import com.estoque.dto.CurvaAbcItem;
import com.estoque.util.Dinheiro;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Classificação ABC (Pareto) em Java puro, sem banco — fácil de testar.
 * Regra: o item entra na classe pelo % acumulado ANTES dele; assim o item que
 * "cruza" 80% continua na classe A (A: até 80%, B: até 95%, C: o restante).
 */
public final class CurvaAbc {

    private static final BigDecimal CEM = BigDecimal.valueOf(100);
    private static final BigDecimal LIMITE_A = BigDecimal.valueOf(80);
    private static final BigDecimal LIMITE_B = BigDecimal.valueOf(95);

    private CurvaAbc() {
    }

    public static List<CurvaAbcItem> calcular(List<ConsumoProduto> consumos) {
        List<ConsumoProduto> ordenados = consumos.stream()
                .sorted(Comparator.comparing(ConsumoProduto::valor).reversed())
                .toList();
        BigDecimal total = ordenados.stream().map(ConsumoProduto::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total.signum() <= 0) {
            return List.of();
        }

        List<CurvaAbcItem> itens = new ArrayList<>(ordenados.size());
        BigDecimal acumulado = BigDecimal.ZERO;
        for (ConsumoProduto c : ordenados) {
            ClasseAbc classe = classificar(acumulado, total);
            acumulado = acumulado.add(c.valor());
            itens.add(new CurvaAbcItem(c.produtoId(), c.sku(), c.nome(), Dinheiro.de(c.valor()),
                    percentual(c.valor(), total), percentual(acumulado, total), classe));
        }
        return itens;
    }

    private static ClasseAbc classificar(BigDecimal acumuladoAntes, BigDecimal total) {
        BigDecimal base = acumuladoAntes.multiply(CEM); // compara sem arredondar
        if (base.compareTo(total.multiply(LIMITE_A)) < 0) {
            return ClasseAbc.A;
        }
        if (base.compareTo(total.multiply(LIMITE_B)) < 0) {
            return ClasseAbc.B;
        }
        return ClasseAbc.C;
    }

    private static BigDecimal percentual(BigDecimal parte, BigDecimal total) {
        return parte.multiply(CEM).divide(total, 2, RoundingMode.HALF_UP);
    }
}
