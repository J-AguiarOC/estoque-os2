import { api } from './cliente';
import type {
  CurvaAbc,
  LinhaCaixa,
  LinhaDevolucao,
  LinhaDia,
  LinhaForma,
  LinhaOperador,
  LinhaProduto,
  Produto,
  Relatorio,
  TotalCaixas,
  TotalDevolucoes,
  ValorEstoque,
} from './tipos';

/** Relatórios de vendas e caixa: tipo → formato da resposta. */
export interface RelatoriosVendas {
  periodo: Relatorio<LinhaDia>;
  formas: Relatorio<LinhaForma>;
  operadores: Relatorio<LinhaOperador>;
  produtos: Relatorio<LinhaProduto>;
  devolucoes: Relatorio<LinhaDevolucao, TotalDevolucoes>;
  caixas: Relatorio<LinhaCaixa, TotalCaixas>;
}

export type TipoRelatorioVendas = keyof RelatoriosVendas;

/** Parâmetros de paginas/relatorios/relatorios (de, ate, operador). */
export function relatorioVendas<K extends TipoRelatorioVendas>(tipo: K, params: URLSearchParams): Promise<RelatoriosVendas[K]> {
  return api.get<RelatoriosVendas[K]>(`/api/relatorios/vendas/${tipo}?${params}`);
}

/** O mesmo relatório em CSV (Excel pt-BR), como download. */
export function baixarRelatorioVendas(tipo: TipoRelatorioVendas, params: URLSearchParams, arquivo: string): Promise<void> {
  return api.baixar(`/api/relatorios/vendas/${tipo}/csv?${params}`, arquivo);
}

/** Cupom de 80 mm do fechamento (só de caixa fechado). */
export function comprovanteFechamento(caixaId: number): Promise<string> {
  return api.texto(`/api/caixas/${caixaId}/comprovante`);
}

/** ADMIN, ESTOQUE e VENDAS. */
export function baixoEstoque(): Promise<Produto[]> {
  return api.get<Produto[]>('/api/relatorios/baixo-estoque');
}

/** ADMIN e ESTOQUE. */
export function valorEstoque(): Promise<ValorEstoque> {
  return api.get<ValorEstoque>('/api/relatorios/estoque/valor');
}

export function baixarValorEstoque(): Promise<void> {
  return api.baixar('/api/relatorios/estoque/valor/csv', 'valor-estoque.csv');
}

/** ADMIN e ESTOQUE. Período em inicio/fim (nomes antigos da API). */
export function curvaAbc(de: string, ate: string): Promise<CurvaAbc> {
  return api.get<CurvaAbc>(`/api/relatorios/curva-abc?${new URLSearchParams({ inicio: de, fim: ate })}`);
}

export function baixarCurvaAbc(de: string, ate: string): Promise<void> {
  return api.baixar(`/api/relatorios/curva-abc/csv?${new URLSearchParams({ inicio: de, fim: ate })}`, `curva-abc_${de}_${ate}.csv`);
}
