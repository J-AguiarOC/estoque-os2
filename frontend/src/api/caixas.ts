import { api, ErroApi } from './cliente';
import type { Caixa } from './tipos';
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
