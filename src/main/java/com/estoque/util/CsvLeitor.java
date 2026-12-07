package com.estoque.util;

import com.estoque.exception.BusinessException;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Leitor de CSV mínimo, o par do {@link Csv}: aceita o que o Excel pt-BR grava.
 * <ul>
 *   <li>Codificação: UTF-8 (com ou sem BOM); se o arquivo não for UTF-8 válido, Windows-1252 ("CSV" do Excel).</li>
 *   <li>Separador: {@code ;} ou {@code ,}, decidido pela primeira linha (cabeçalho).</li>
 *   <li>Aspas como no RFC 4180 ({@code ""} dentro de aspas é uma aspa; quebra de linha dentro de aspas vale).</li>
 * </ul>
 * Linhas totalmente vazias são puladas. Cada registro guarda a linha física do arquivo em que começa (1 = cabeçalho),
 * para a mensagem de erro bater com o que o usuário vê no editor.
 */
public final class CsvLeitor {

    private static final Charset WINDOWS_1252 = Charset.forName("windows-1252");

    public record Registro(int linha, List<String> celulas) {
    }

    private CsvLeitor() {
    }

    public static List<Registro> ler(byte[] bytes) {
        return ler(decodificar(bytes));
    }

    static String decodificar(byte[] bytes) {
        int inicio = 0;
        if (bytes.length >= 3 && (bytes[0] & 0xFF) == 0xEF && (bytes[1] & 0xFF) == 0xBB && (bytes[2] & 0xFF) == 0xBF) {
            inicio = 3;
        }
        ByteBuffer buffer = ByteBuffer.wrap(bytes, inicio, bytes.length - inicio);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(buffer).toString();
        } catch (CharacterCodingException e) {
            return new String(bytes, inicio, bytes.length - inicio, WINDOWS_1252);
        }
    }

    public static List<Registro> ler(String texto) {
        char separador = separador(texto);
        List<Registro> registros = new ArrayList<>();
        List<String> atual = new ArrayList<>();
        StringBuilder celula = new StringBuilder();
        boolean entreAspas = false;
        boolean celulaComAspas = false;
        int linha = 1;
        int linhaDoRegistro = 1;
        int i = 0;
        int n = texto.length();
        while (i < n) {
            char c = texto.charAt(i);
            if (entreAspas) {
                if (c == '"') {
                    if (i + 1 < n && texto.charAt(i + 1) == '"') {
                        celula.append('"');
                        i++;
                    } else {
                        entreAspas = false;
                    }
                } else {
                    if (c == '\n') {
                        linha++;
                    }
                    celula.append(c);
                }
            } else if (c == '"' && celula.isEmpty() && !celulaComAspas) {
                entreAspas = true;
                celulaComAspas = true;
            } else if (c == separador) {
                atual.add(celula.toString());
                celula.setLength(0);
                celulaComAspas = false;
            } else if (c == '\r' || c == '\n') {
                if (c == '\r' && i + 1 < n && texto.charAt(i + 1) == '\n') {
                    i++;
                }
                atual.add(celula.toString());
                adicionar(registros, linhaDoRegistro, atual);
                atual = new ArrayList<>();
                celula.setLength(0);
                celulaComAspas = false;
                linha++;
                linhaDoRegistro = linha;
            } else {
                celula.append(c);
            }
            i++;
        }
        if (entreAspas) {
            throw new BusinessException("Aspas sem fechamento a partir da linha %d do arquivo".formatted(linhaDoRegistro));
        }
        if (!celula.isEmpty() || !atual.isEmpty() || celulaComAspas) {
            atual.add(celula.toString());
            adicionar(registros, linhaDoRegistro, atual);
        }
        return registros;
    }

    private static void adicionar(List<Registro> registros, int linha, List<String> celulas) {
        if (celulas.stream().allMatch(String::isBlank)) {
            return; // linha vazia (ou só ";;;", como o Excel deixa no fim)
        }
        registros.add(new Registro(linha, List.copyOf(celulas)));
    }

    /** {@code ;} se aparecer na primeira linha (fora de aspas), senão {@code ,}. */
    private static char separador(String texto) {
        boolean entreAspas = false;
        for (int i = 0; i < texto.length(); i++) {
            char c = texto.charAt(i);
            if (c == '"') {
                entreAspas = !entreAspas;
            } else if (!entreAspas && (c == '\n' || c == '\r')) {
                break;
            } else if (!entreAspas && c == ';') {
                return ';';
            }
        }
        return ',';
    }
}
