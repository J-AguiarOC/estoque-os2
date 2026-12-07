package com.estoque.dto;

import com.estoque.model.UnidadeMedida;

import java.math.BigDecimal;
import java.util.List;

/**
 * Resultado da importação de produtos por planilha. Com {@code simulacao} nada foi gravado.
 * Sem simulação, {@code importados} > 0 só quando {@code erros} está vazio: é tudo ou nada.
 *
 * @param linhas     produtos no arquivo (sem o cabeçalho e as linhas vazias)
 * @param erros      até {@link #MAXIMO_ERROS} erros, na ordem do arquivo; o total está em {@code totalErros}
 * @param previa     as primeiras {@link #MAXIMO_PREVIA} linhas válidas, para conferir na tela
 */
public record ImportacaoProdutosResponse(
        boolean simulacao,
        int linhas,
        int validas,
        int importados,
        List<String> colunasIgnoradas,
        int totalErros,
        List<ErroLinha> erros,
        List<Previa> previa) {

    public static final int MAXIMO_ERROS = 200;
    public static final int MAXIMO_PREVIA = 50;

    /** {@code linha} é a do arquivo, contando o cabeçalho como 1 (a mesma que o Excel mostra). */
    public record ErroLinha(int linha, String mensagem) {
    }

    public record Previa(int linha, String sku, String nome, String codigoBarras, BigDecimal precoVenda,
                         UnidadeMedida unidade, BigDecimal estoqueInicial) {
    }
}
