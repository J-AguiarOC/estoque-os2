package com.estoque.dto;

import com.estoque.model.UnidadeMedida;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * O estoque NÃO é informado aqui: ele só muda por movimentações.
 * unidade opcional: UN ao criar; ao atualizar, omitida mantém a atual.
 * codigoBarras opcional, como a unidade: ao atualizar, omitido mantém o atual e "" remove.
 */
public record ProdutoRequest(
        @NotBlank @Size(max = 50) String sku,
        @NotBlank @Size(max = 120) String nome,
        @Size(max = 255) String descricao,
        @NotNull @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal precoCusto,
        @NotNull @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal precoVenda,
        @PositiveOrZero @Digits(integer = 12, fraction = 3) BigDecimal estoqueMinimo,
        UnidadeMedida unidade,
        @Pattern(regexp = "(\\d{8,14})?", message = "deve ter de 8 a 14 dígitos") String codigoBarras) {

    /** Produto sem código de barras. */
    public ProdutoRequest(String sku, String nome, String descricao, BigDecimal precoCusto, BigDecimal precoVenda,
                          BigDecimal estoqueMinimo, UnidadeMedida unidade) {
        this(sku, nome, descricao, precoCusto, precoVenda, estoqueMinimo, unidade, null);
    }
}
