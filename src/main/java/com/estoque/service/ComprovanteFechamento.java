package com.estoque.service;

import com.estoque.dto.RelatorioVendas;
import com.estoque.dto.RelatorioVendas.FormaCaixa;
import com.estoque.model.FormaPagamento;

import java.math.BigDecimal;

import static com.estoque.service.Cupom.reais;

/**
 * Resumo do fechamento de caixa em cupom de 80 mm, para imprimir e conferir com a gaveta e os extratos.
 * Mostra de onde vem o esperado de cada forma (no dinheiro: fundo + vendas − reembolsos + suprimentos
 * − sangrias), o contado e a diferença, com linhas para assinatura. Função pura sobre o DTO.
 */
public final class ComprovanteFechamento {

    private ComprovanteFechamento() {
    }

    public static String html(RelatorioVendas.Caixa c) {
        Cupom cupom = new Cupom()
                .titulo("FECHAMENTO DE CAIXA")
                .centro(Cupom.SEM_VALOR_FISCAL)
                .separador()
                .linha("Caixa nº " + c.caixaId(), "Operador: " + c.operador())
                .linha("Abertura", c.dataAbertura().format(Comprovante.DATA_HORA))
                .linha("Fechamento", c.dataFechamento().format(Comprovante.DATA_HORA))
                .linha("Fechado por", c.fechadoPor())
                .linha("Vendas", String.valueOf(c.vendas()))
                .linha("Cancelamentos e devoluções", String.valueOf(c.devolucoes()));

        for (FormaCaixa f : c.formas()) {
            cupom.separador().item(Comprovante.nomeForma(f.forma()).toUpperCase());
            if (f.forma() == FormaPagamento.DINHEIRO) {
                cupom.detalhe("Fundo de troco", reais(c.fundoTroco()));
                cupom.detalhe("+ Vendas (sem o troco)", reais(f.vendas()));
                cupom.detalhe("- Reembolsos", reais(f.reembolsos()));
                cupom.detalhe("+ Suprimentos", reais(c.suprimentos()));
                cupom.detalhe("- Sangrias", reais(c.sangrias()));
            } else {
                cupom.detalhe("+ Vendas", reais(f.vendas()));
                cupom.detalhe("- Reembolsos", reais(f.reembolsos()));
            }
            cupom.detalhe("= Esperado", reais(f.esperado()))
                    .detalhe("Contado", reais(f.contado()))
                    .detalhe("Diferença", diferenca(f.diferenca()));
        }

        cupom.separador()
                .linha("Total esperado", reais(c.totalEsperado()))
                .linha("Total contado", reais(c.totalContado()))
                .total("DIFERENÇA", diferenca(c.diferenca()));
        if (c.observacao() != null) {
            cupom.texto("Obs.: " + c.observacao());
        }
        cupom.assinatura("Operador").assinatura("Conferido por");
        cupom.separador().aviso(Cupom.SEM_VALOR_FISCAL);
        return cupom.html("Fechamento do caixa " + c.caixaId());
    }

    /** "confere", "sobra R$ 2,00" ou "falta R$ 5,00": o sinal sozinho é fácil de ler errado no papel. */
    static String diferenca(BigDecimal valor) {
        if (valor.signum() == 0) {
            return "confere";
        }
        return (valor.signum() > 0 ? "sobra " : "falta ") + reais(valor.abs());
    }
}
