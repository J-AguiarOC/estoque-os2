package com.estoque.service;

import com.estoque.model.Perfil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * Desconto máximo (% do subtotal bruto, somando itens e venda) que cada perfil aplica sozinho.
 * ADMIN não tem limite; perfil sem limite configurado não dá desconto (falha fechada).
 * Valores em {@code app.pdv.limite-desconto-percentual} (decisão do cliente, escopo seção 10).
 */
@Component
public class LimiteDesconto {

    private final BigDecimal caixa;
    private final BigDecimal vendas;

    public LimiteDesconto(@Value("${app.pdv.limite-desconto-percentual.caixa:0}") BigDecimal caixa,
                          @Value("${app.pdv.limite-desconto-percentual.vendas:0}") BigDecimal vendas) {
        this.caixa = caixa;
        this.vendas = vendas;
    }

    /** O maior limite entre os perfis operacionais: desconto acima dele (só o ADMIN dá) vai para a auditoria. */
    public BigDecimal maiorLimite() {
        return caixa.max(vendas);
    }

    /** Vazio = sem limite (ADMIN). */
    public Optional<BigDecimal> de(Perfil perfil) {
        return switch (perfil) {
            case ADMIN -> Optional.empty();
            case CAIXA -> Optional.of(caixa);
            case VENDAS -> Optional.of(vendas);
            case ESTOQUE -> Optional.of(BigDecimal.ZERO);
        };
    }
}
