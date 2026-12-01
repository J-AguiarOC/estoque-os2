import { api } from './cliente';
import type { VendaRequest, VendaResponse } from './tipos';

/**
 * Venda inteira, tudo ou nada. A mesma chave no reenvio do mesmo pedido devolve a venda já gravada
 * (sem baixar de novo); chave nova para cada venda nova.
 */
export function finalizarVenda(pedido: VendaRequest, chave: string): Promise<VendaResponse> {
  return api.post<VendaResponse>('/api/vendas', pedido, { cabecalhos: { 'Idempotency-Key': chave } });
}

/** HTML do comprovante não fiscal (80 mm). */
export function comprovanteHtml(vendaId: number): Promise<string> {
  return api.texto(`/api/vendas/${vendaId}/comprovante`);
}
