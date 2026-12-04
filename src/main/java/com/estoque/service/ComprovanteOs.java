package com.estoque.service;

import com.estoque.dto.ItemOrdemServicoResponse;
import com.estoque.dto.OrdemServicoResponse;
import com.estoque.model.StatusOrdemServico;
import com.estoque.util.Quantidade;

import static com.estoque.service.Comprovante.DATA_HORA;
import static com.estoque.service.Cupom.reais;

/**
 * Via da ordem de serviço para o cliente, em cupom de 80 mm e SEM valor fiscal.
 * Função pura sobre o DTO da OS; o escape de HTML e a altura da página ficam no {@link Cupom}.
 */
public final class ComprovanteOs {

    private ComprovanteOs() {
    }

    public static String html(OrdemServicoResponse os) {
        Cupom c = new Cupom()
                .titulo("ORDEM DE SERVIÇO")
                .centro(Cupom.SEM_VALOR_FISCAL)
                .separador()
                .linha("OS nº " + os.id(), os.dataAbertura().format(DATA_HORA))
                .texto("Cliente: " + os.cliente())
                .texto("Situação: " + situacao(os.status()));
        if (os.dataFechamento() != null) {
            c.texto("Encerrada em " + os.dataFechamento().format(DATA_HORA));
        }
        if (os.status() == StatusOrdemServico.CANCELADA) {
            c.aviso("OS CANCELADA");
        }
        if (temTexto(os.descricaoProblema())) {
            c.separador().texto("Problema relatado:").texto(os.descricaoProblema());
        }
        if (temTexto(os.solucao())) {
            c.separador().texto("Serviço realizado:").texto(os.solucao());
        }

        c.separador();
        if (os.itens().isEmpty()) {
            c.texto("Sem peças.");
        }
        for (ItemOrdemServicoResponse i : os.itens()) {
            c.item(i.sku() + " " + i.produto())
                    .detalhe(Quantidade.formatar(i.quantidade(), i.unidade()) + " x " + reais(i.precoUnitario()),
                            reais(i.subtotal()));
        }
        c.separador()
                .linha("Peças", reais(os.valorPecas()))
                .linha("Mão de obra", reais(os.valorMaoDeObra()))
                .total("TOTAL", reais(os.valorTotal()))
                .separador()
                .assinatura("Assinatura do cliente")
                .aviso(Cupom.SEM_VALOR_FISCAL)
                .centro("Este documento não possui valor fiscal e não substitui a nota fiscal.");
        return c.html("OS " + os.id());
    }

    static String situacao(StatusOrdemServico status) {
        return switch (status) {
            case ABERTA -> "Aberta";
            case EM_ANDAMENTO -> "Em andamento";
            case AGUARDANDO_PECAS -> "Aguardando peças";
            case FINALIZADA -> "Finalizada";
            case CANCELADA -> "Cancelada";
        };
    }

    private static boolean temTexto(String s) {
        return s != null && !s.isBlank();
    }
}
