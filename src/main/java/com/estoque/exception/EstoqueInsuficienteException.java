package com.estoque.exception;

import com.estoque.model.Produto;
import com.estoque.model.UnidadeMedida;
import com.estoque.util.Quantidade;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Falta de estoque em venda ou OS (HTTP 422). Além do texto, leva a lista de faltas,
 * que o ApiExceptionHandler põe no Problem Details para a tela destacar cada item.
 */
public class EstoqueInsuficienteException extends BusinessException {

    public record Falta(Long produtoId, String sku, String nome, UnidadeMedida unidade,
                        BigDecimal disponivel, BigDecimal necessario) {

        public static Falta de(Produto p, BigDecimal necessario) {
            return new Falta(p.getId(), p.getSku(), p.getNome(), p.getUnidade(), p.getQuantidadeEstoque(), necessario);
        }

        String texto() {
            return "%s - %s (disponível %s, necessário %s)".formatted(sku, nome,
                    Quantidade.formatar(disponivel, unidade),
                    Quantidade.formatar(necessario, unidade));
        }
    }

    private final List<Falta> faltas;

    /** Mensagem: prefixo + as faltas separadas por "; " (o mesmo texto de antes da lista existir). */
    public EstoqueInsuficienteException(String prefixo, List<Falta> faltas) {
        super(prefixo + faltas.stream().map(Falta::texto).collect(Collectors.joining("; ")));
        this.faltas = List.copyOf(faltas);
    }

    public List<Falta> getFaltas() {
        return faltas;
    }
}
