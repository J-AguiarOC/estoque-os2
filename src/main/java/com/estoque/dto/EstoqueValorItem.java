package com.estoque.dto;

import com.estoque.model.UnidadeMedida;
import com.estoque.util.Dinheiro;

import java.math.BigDecimal;

/** Um produto no relatório de valor do estoque; vem direto da consulta (projeção, sem carregar a entidade). */
public record EstoqueValorItem(
        Long produtoId,
        String sku,
        String nome,
        UnidadeMedida unidade,
        BigDecimal quantidade,
        @Custo BigDecimal precoCusto,
        BigDecimal precoVenda,
        @Custo BigDecimal valorCusto,
        BigDecimal valorVenda) {

    /** Usado pela consulta JPQL ({@code select new ...}): os valores são preço × quantidade, em centavos. */
    public EstoqueValorItem(Long produtoId, String sku, String nome, UnidadeMedida unidade, BigDecimal quantidade,
                            BigDecimal precoCusto, BigDecimal precoVenda) {
        this(produtoId, sku, nome, unidade, quantidade, precoCusto, precoVenda,
                Dinheiro.de(precoCusto.multiply(quantidade)), Dinheiro.de(precoVenda.multiply(quantidade)));
    }
}
