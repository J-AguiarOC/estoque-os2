package com.estoque.dto;

import com.estoque.model.FormaPagamento;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/**
 * Venda inteira num pedido só (itens e pagamentos), processada tudo ou nada.
 * <ul>
 *   <li>{@code precoUnitario} do item: opcional; diferente do cadastro, só o ADMIN;</li>
 *   <li>{@code desconto} (item e venda): em reais; acima do limite do perfil, só o ADMIN;</li>
 *   <li>pagamento em dinheiro: {@code valor} é o que o cliente entregou (o troco é calculado);</li>
 *   <li>{@code clienteId}: opcional, cliente ativo do cadastro (escopo 4.2).</li>
 * </ul>
 */
public record VendaRequest(
        @NotEmpty @Size(max = 200) @Valid List<Item> itens,
        @PositiveOrZero @Digits(integer = 12, fraction = 2) BigDecimal desconto,
        @NotEmpty @Size(max = 10) @Valid List<Pagamento> pagamentos,
        Long clienteId) {

    /** Venda sem cliente identificado. */
    public VendaRequest(List<Item> itens, BigDecimal desconto, List<Pagamento> pagamentos) {
        this(itens, desconto, pagamentos, null);
    }

    public record Item(
            @NotNull Long produtoId,
            @NotNull @Positive @Digits(integer = 12, fraction = 3) BigDecimal quantidade,
            @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal precoUnitario,
            @PositiveOrZero @Digits(integer = 12, fraction = 2) BigDecimal desconto) {
    }

    public record Pagamento(
            @NotNull FormaPagamento forma,
            @NotNull @Positive @Digits(integer = 12, fraction = 2) BigDecimal valor) {
    }
}
