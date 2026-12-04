/** Monta o POST /api/vendas e cuida da chave de idempotência. */
import type { VendaRequest } from '../../api/tipos';
import { centavosParaApi } from '../../util/dinheiro';
import { milesimosParaApi } from '../../util/quantidade';
import type { Carrinho } from './carrinho';
import type { PagamentoTela } from './pagamento';

/** Chave usada e o pedido que ela identifica. */
export interface ControleChave {
  chave: string;
  assinatura: string;
}

export function montarPedido(c: Carrinho, pagamentos: PagamentoTela[]): VendaRequest {
  return {
    itens: c.itens.map((i) => ({
      produtoId: i.produtoId,
      quantidade: milesimosParaApi(i.quantidade),
      // sem preço = preço do cadastro; só o ADMIN muda (a API confere)
      ...(i.preco !== i.precoTabela ? { precoUnitario: centavosParaApi(i.preco) } : {}),
      ...(i.desconto > 0 ? { desconto: centavosParaApi(i.desconto) } : {}),
    })),
    ...(c.descontoVenda > 0 ? { desconto: centavosParaApi(c.descontoVenda) } : {}),
    pagamentos: pagamentos.map((p) => ({ forma: p.forma, valor: centavosParaApi(p.valor) })),
    ...(c.cliente ? { clienteId: c.cliente.id } : {}),
  };
}

/**
 * Mesmo pedido, mesma chave: o reenvio (duplo Enter, erro de rede, F5) devolve a venda já gravada.
 * Pedido diferente, chave nova: a API dá 409 para a mesma chave com outro conteúdo.
 */
export function chaveDoPedido(atual: ControleChave | null, pedido: VendaRequest, gerar: () => string): ControleChave {
  const assinatura = JSON.stringify(pedido);
  return atual?.assinatura === assinatura ? atual : { chave: gerar(), assinatura };
}

/** 32 caracteres hexadecimais. getRandomValues funciona também fora de HTTPS (randomUUID, não). */
export function gerarChave(): string {
  const bytes = crypto.getRandomValues(new Uint8Array(16));
  return Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('');
}
