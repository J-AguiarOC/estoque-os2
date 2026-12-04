package com.estoque.util;

import com.estoque.exception.CampoInvalidoException;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Limites dos filtros por data (AUDITORIA #25 e #48): relatório de até {@value #MAXIMO_DIAS} dias (um ano,
 * com folga para o bissexto) e datas entre {@value #ANO_MINIMO} e {@value #ANO_MAXIMO}, para que um
 * {@code ate=+999999999-12-31} dê 400 e não estoure no {@code plusDays(1)}.
 */
public final class Periodos {

    public static final int MAXIMO_DIAS = 366;
    public static final int ANO_MINIMO = 2000;
    public static final int ANO_MAXIMO = 2999;

    private Periodos() {
    }

    /** 400 em {@code erros.<campo>} se a data estiver fora do intervalo aceito; nula passa. */
    public static void conferirAno(LocalDate data, String campo) {
        if (data != null && (data.getYear() < ANO_MINIMO || data.getYear() > ANO_MAXIMO)) {
            throw new CampoInvalidoException(campo,
                    "Data fora do intervalo aceito (%d a %d)".formatted(ANO_MINIMO, ANO_MAXIMO));
        }
    }

    /** Período [de, ate] (dias inteiros) com no máximo {@value #MAXIMO_DIAS} dias. */
    public static boolean longoDemais(LocalDate de, LocalDate ate) {
        return ChronoUnit.DAYS.between(de, ate) + 1 > MAXIMO_DIAS;
    }

    public static String mensagemLongoDemais() {
        return "O período pode ter no máximo %d dias".formatted(MAXIMO_DIAS);
    }
}
