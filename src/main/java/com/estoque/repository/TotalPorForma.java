package com.estoque.repository;

import com.estoque.model.FormaPagamento;

import java.math.BigDecimal;

/** Total recebido em vendas por forma de pagamento: o que o fechamento do caixa compara com o contado. */
public record TotalPorForma(FormaPagamento forma, BigDecimal total) {
}
