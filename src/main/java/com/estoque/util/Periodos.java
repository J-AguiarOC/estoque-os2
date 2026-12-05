package com.estoque.util;

import com.estoque.exception.CampoInvalidoException;

import java.time.LocalDate;
import java.time.LocalDateTime;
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

    /** Intervalo [inicio, fim) de uma consulta por data. */
    public record Intervalo(LocalDateTime inicio, LocalDateTime fim) {
    }

    private static final LocalDateTime SEM_INICIO = LocalDateTime.of(1970, 1, 1, 0, 0);
    private static final LocalDateTime SEM_FIM = LocalDateTime.of(9999, 1, 1, 0, 0);

    /**
     * Filtro de lista com {@code de} e {@code ate} opcionais (dias inteiros): confere o ano das duas e a
     * ordem (400 no campo); sem uma delas, o intervalo fica aberto daquele lado.
     */
    public static Intervalo doFiltro(LocalDate de, LocalDate ate) {
        conferirAno(de, "de");
        conferirAno(ate, "ate");
        if (de != null && ate != null && de.isAfter(ate)) {
            throw new CampoInvalidoException("de", "A data inicial deve ser anterior ou igual à final");
        }
        return new Intervalo(de == null ? SEM_INICIO : de.atStartOfDay(),
                ate == null ? SEM_FIM : ate.plusDays(1).atStartOfDay());
    }

    /** Período [de, ate] (dias inteiros) com no máximo {@value #MAXIMO_DIAS} dias. */
    public static boolean longoDemais(LocalDate de, LocalDate ate) {
        return ChronoUnit.DAYS.between(de, ate) + 1 > MAXIMO_DIAS;
    }

    public static String mensagemLongoDemais() {
        return "O período pode ter no máximo %d dias".formatted(MAXIMO_DIAS);
    }
}
