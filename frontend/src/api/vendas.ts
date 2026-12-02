import { api } from './cliente';
import type { CancelamentoRequest, DevolucaoRequest, Pagina, VendaRequest, VendaResponse, VendaResumo } from './tipos';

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

/** Histórico, mais recentes primeiro. Os parâmetros vêm de paginas/vendas/filtro. */
export function listarVendas(params: URLSearchParams): Promise<Pagina<VendaResumo>> {
  return api.get<Pagina<VendaResumo>>(`/api/vendas?${params}`);
}

export function buscarVenda(id: number): Promise<VendaResponse> {
  return api.get<VendaResponse>(`/api/vendas/${id}`);
}

/** Só ADMIN. */
export function cancelarVenda(id: number, req: CancelamentoRequest): Promise<VendaResponse> {
  return api.post<VendaResponse>(`/api/vendas/${id}/cancelar`, req);
}

/** Só ADMIN. */
export function devolverItens(id: number, req: DevolucaoRequest): Promise<VendaResponse> {
  return api.post<VendaResponse>(`/api/vendas/${id}/devolucoes`, req);
}
