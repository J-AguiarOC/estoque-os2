import { api, ErroApi } from './cliente';
import type { Caixa, CaixaResumo, FecharCaixaRequest, Pagina, StatusCaixa } from './tipos';
import { centavosParaApi } from '../util/dinheiro';

/** O caixa aberto de quem está logado, ou null se não houver. */
export async function caixaAtual(): Promise<Caixa | null> {
  try {
    return await api.get<Caixa>('/api/caixas/atual');
  } catch (erro) {
    if (erro instanceof ErroApi && erro.status === 404) return null;
    throw erro;
  }
}

export function abrirCaixa(fundoTrocoCentavos: number): Promise<Caixa> {
  return api.post<Caixa>('/api/caixas/abrir', { fundoTroco: centavosParaApi(fundoTrocoCentavos) });
}

export type TipoMovimentoCaixa = 'sangria' | 'suprimento';

/** Sangria retira dinheiro da gaveta; suprimento reforça o troco. Motivo obrigatório. */
export function movimentarCaixa(id: number, tipo: TipoMovimentoCaixa, valorCentavos: number, motivo: string): Promise<Caixa> {
  return api.post<Caixa>(`/api/caixas/${id}/${tipo}`, { valor: centavosParaApi(valorCentavos), motivo });
}

export function fecharCaixa(id: number, req: FecharCaixaRequest): Promise<Caixa> {
  return api.post<Caixa>(`/api/caixas/${id}/fechar`, req);
}

export function buscarCaixa(id: number): Promise<Caixa> {
  return api.get<Caixa>(`/api/caixas/${id}`);
}

/** O CAIXA recebe só os próprios; o filtro de operador vale para ADMIN e VENDAS. */
export function listarCaixas(status: StatusCaixa | '', operador: string, pagina: number, tamanho = 10): Promise<Pagina<CaixaResumo>> {
  const params = new URLSearchParams({ page: String(pagina), size: String(tamanho) });
  if (status) params.set('status', status);
  if (operador.trim()) params.set('operador', operador.trim());
  return api.get<Pagina<CaixaResumo>>(`/api/caixas?${params}`);
}
